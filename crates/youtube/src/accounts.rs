use std::collections::HashSet;
use std::time::Duration;

use anyhow::{Context as _, Result};
use music::{AccountChoice, SignInFailure, SignInProblem, UserProfile};
use sha2::{Digest, Sha256};
use ytmusic::{Identity, Profile, YtMusic};

const LIMIT: usize = 8;
const DISCOVERY_TIMEOUT: Duration = Duration::from_secs(30);

/// One profile found in a signed-in YouTube browser session.
#[derive(Clone)]
pub struct Account {
    /// The browser session index that owns the profile.
    pub index: usize,
    /// The provider-native profile identity.
    pub identity: Identity,
    /// The profile read from this exact browser-session slot during discovery.
    slot_profile: Profile,
    scope_id: String,
}

impl Account {
    /// Creates one account with an opaque scope identity and its slot profile.
    fn new(index: usize, identity: Identity, slot_profile: Profile) -> Option<Self> {
        let scope_id = stable_scope_id(&identity)?;
        Some(Self {
            index,
            identity,
            slot_profile,
            scope_id,
        })
    }

    /// The YouTube profile page this account uses, when it has one.
    pub fn page_id(&self) -> Option<&str> {
        self.identity.page_id.as_deref()
    }

    /// The stable, opaque account id used to select this profile.
    pub fn id(&self) -> String {
        self.scope_id.clone()
    }

    /// The listener-facing name and detail of this profile.
    pub fn choice(&self) -> AccountChoice {
        AccountChoice {
            id: self.id(),
            name: self.identity.profile.name.clone(),
            detail: self.identity.profile.email.clone(),
        }
    }

    /// Whether the provider-reported profile belongs to this account.
    ///
    /// The live profile uses its email address when the provider exposes one and its
    /// display name otherwise. The comparison uses the same fallback from the exact
    /// discovery slot, so an email from one profile is never compared with a name
    /// from another. A mismatch means the browser session opened a different account
    /// than the one the listener chose.
    pub fn matches_profile(&self, profile: &UserProfile) -> bool {
        let expected_name = normalized(&self.slot_profile.name);
        let expected_id = self
            .slot_profile
            .email
            .as_deref()
            .map(normalized)
            .unwrap_or_else(|| expected_name.clone());
        normalized(&profile.id) == expected_id && normalized(&profile.display_name) == expected_name
    }
}

/// Hashes the provider's stable profile material into an opaque scope id.
///
/// A page id is preferred. An email address is the fallback for accounts that
/// have no page id. Display names are deliberately not used because they are
/// mutable and need not be unique.
fn stable_scope_id(identity: &Identity) -> Option<String> {
    let (kind, value) = match (
        identity.page_id.as_deref().map(str::trim),
        identity.profile.email.as_deref().map(str::trim),
    ) {
        (Some(page), _) if !page.is_empty() => ("page", page.to_owned()),
        (_, Some(email)) if !email.is_empty() => ("email", email.to_lowercase()),
        _ => return None,
    };
    let material = format!("youtube-profile-v1\0{kind}\0{value}");
    let digest = Sha256::digest(material.as_bytes());
    let mut opaque = String::with_capacity("ytp1-".len() + digest.len() * 2);
    opaque.push_str("ytp1-");
    for byte in digest {
        use std::fmt::Write as _;
        write!(opaque, "{byte:02x}").expect("writing to a string cannot fail");
    }
    Some(opaque)
}

/// Finds one profile by its exact stable account id.
///
/// The lookup never falls back to a different profile: restoring a stored
/// session must fail closed when the browser's account order or identity has
/// changed.
pub fn account_by_id<'a>(accounts: &'a [Account], account_id: &str) -> Option<&'a Account> {
    accounts.iter().find(|account| account.id() == account_id)
}

/// Finds the profiles in a browser session, ignoring a failed lookup.
#[cfg(feature = "desktop")]
pub async fn list(cookies: &str) -> Vec<Account> {
    discover(cookies).await.unwrap_or_default()
}

/// Finds every profile accepted by one signed-in browser session.
///
/// A network failure keeps its own error so the Android bridge can mark it retryable. A
/// response with no account is a refused credential rather than a provider outage.
pub async fn discover(cookies: &str) -> Result<Vec<Account>> {
    match tokio::time::timeout(DISCOVERY_TIMEOUT, discover_accounts(cookies)).await {
        Ok(result) => result,
        Err(_) => Err(anyhow::anyhow!("YouTube account discovery timed out"))
            .context("cannot reach YouTube"),
    }
}

/// Reads the active profile for each browser-session slot and binds it to that slot.
///
/// The account-switcher response names every profile for every slot. Asking the
/// provider for the active profile of each slot is what establishes ownership;
/// treating the switcher order as the slot order can open the wrong Google
/// account.
async fn discover_accounts(cookies: &str) -> Result<Vec<Account>> {
    let mut slots = Vec::new();
    for index in 0..LIMIT {
        let profile = match YtMusic::with_cookies(cookies)
            .as_user(index)
            .profile()
            .await
        {
            Ok(profile) => profile,
            Err(error) => {
                let reason = format!("{error:#}");
                if index == 0 {
                    if is_credential_rejection(&error) {
                        return Err(SignInFailure(SignInProblem::Credentials))
                            .context("YouTube did not accept the browser session");
                    }
                    if music::trouble::blocked(&reason) {
                        return Err(error).context("YouTube refuses this network");
                    }
                    if is_transport_trouble(&reason) {
                        return Err(error).context("cannot reach YouTube");
                    }
                    return Err(error).context("YouTube did not answer the account request");
                }
                if is_transport_trouble(&reason) {
                    return Err(error).context("cannot read every YouTube account slot");
                }
                log::debug!("youtube: authuser {index} names no account: {error:#}");
                break;
            }
        };
        slots.push((index, profile));
    }

    if slots.is_empty() {
        return Err(anyhow::anyhow!("YouTube returned no active account"))
            .context("the browser session did not identify an account");
    }

    // The switcher is optional metadata. It carries page ids that make the
    // scope id stronger, but the per-slot profiles above are the authority for
    // which account owns which slot.
    let identities = match YtMusic::with_cookies(cookies).as_user(0).identities().await {
        Ok(identities) => identities,
        Err(error) => {
            log::debug!("youtube: the account switcher did not answer: {error:#}");
            Vec::new()
        }
    };

    let accounts = accounts_for_slots(&identities, &slots);
    if accounts.is_empty() {
        return Err(anyhow::anyhow!(
            "YouTube returned profiles without a stable identity"
        ))
        .context("the browser session cannot identify a selectable account");
    }
    Ok(accounts)
}

/// Binds each slot profile to the matching switcher identity when it is safe.
///
/// A profile with several indistinguishable switcher entries is left out
/// rather than being guessed at. The per-slot profile still provides a stable
/// secondary identity when the switcher has no page id for it.
fn accounts_for_slots(identities: &[Identity], slots: &[(usize, Profile)]) -> Vec<Account> {
    let mut found = Vec::new();
    let mut seen = HashSet::new();
    let mut claimed = HashSet::new();
    for (index, profile) in slots {
        let identity = match matching_identity(identities, profile, &mut claimed) {
            IdentityMatch::Unique(identity) => identity.clone(),
            IdentityMatch::Duplicate(identity) => identity.clone(),
            IdentityMatch::Ambiguous => {
                log::warn!("youtube: authuser {index} has an ambiguous profile identity");
                continue;
            }
            IdentityMatch::Missing => Identity {
                profile: profile.clone(),
                page_id: None,
            },
        };
        let Some(account) = Account::new(*index, identity, profile.clone()) else {
            log::warn!(
                "youtube: authuser {index} has no stable profile identity and cannot be selected"
            );
            continue;
        };
        if seen.insert(account.id()) {
            found.push(account);
        }
    }
    found
}

/// The result of matching one slot profile to the account switcher.
enum IdentityMatch<'a> {
    /// Exactly one switcher identity has the same profile.
    Unique(&'a Identity),
    /// Several switcher entries describe the same canonical account.
    Duplicate(&'a Identity),
    /// Several different accounts look the same, so their owner is unknown.
    Ambiguous,
    /// The switcher did not name this profile.
    Missing,
}

/// Finds the switcher identity that owns one slot profile.
fn matching_identity<'a>(
    identities: &'a [Identity],
    profile: &Profile,
    claimed: &mut HashSet<usize>,
) -> IdentityMatch<'a> {
    let candidates: Vec<(usize, &Identity)> = identities
        .iter()
        .enumerate()
        .filter(|(index, identity)| {
            !claimed.contains(index) && profiles_match(&identity.profile, profile)
        })
        .collect();
    if candidates.is_empty() {
        return IdentityMatch::Missing;
    }
    let ids: HashSet<String> = candidates
        .iter()
        .filter_map(|(_, identity)| stable_scope_id(identity))
        .collect();
    if ids.len() > 1 {
        return IdentityMatch::Ambiguous;
    }
    let (index, identity) = candidates[0];
    claimed.insert(index);
    if candidates.len() == 1 {
        IdentityMatch::Unique(identity)
    } else {
        IdentityMatch::Duplicate(identity)
    }
}

/// Whether two provider profiles describe the same listener-facing account.
fn profiles_match(left: &Profile, right: &Profile) -> bool {
    if normalized(&left.name) != normalized(&right.name) {
        return false;
    }
    match (
        left.email.as_deref().map(normalized),
        right.email.as_deref().map(normalized),
    ) {
        (Some(left), Some(right)) => left == right,
        _ => true,
    }
}

/// Whether a provider failure explicitly rejects the browser credential.
///
/// The transport library flattens HTTP failures into text, so the explicit
/// rejection markers are checked here before Android decides whether it may
/// delete an encrypted session. Transport trouble wins over an untyped marker,
/// because a timeout or a blocked network can carry the same response text.
pub fn is_credential_rejection(error: &anyhow::Error) -> bool {
    if error.chain().any(|cause| {
        cause
            .downcast_ref::<SignInFailure>()
            .is_some_and(|failure| {
                matches!(
                    failure.0,
                    SignInProblem::Credentials | SignInProblem::Password | SignInProblem::Refused
                )
            })
    }) {
        return true;
    }
    let reason = format!("{error:#}").to_lowercase();
    if is_transport_trouble(&reason) {
        return false;
    }
    [
        "status 401",
        "unauthorized",
        "not authenticated",
        "cookies have no sapisid",
        "account menu has no active account",
        "accounts list has no accountitem",
    ]
    .iter()
    .any(|marker| reason.contains(marker))
}

/// Whether a failure describes transport trouble rather than a rejected credential.
fn is_transport_trouble(reason: &str) -> bool {
    music::trouble::blocked(reason)
        || music::trouble::busy(reason)
        || music::trouble::offline(reason)
        || music::trouble::timed_out(reason)
}

/// Normalizes provider profile text for comparison without changing its meaning.
fn normalized(value: &str) -> String {
    value.trim().to_lowercase()
}

#[cfg(test)]
mod tests {
    use music::{SignInFailure, SignInProblem, UserProfile};
    use ytmusic::{Identity, Profile};

    use super::{Account, account_by_id, accounts_for_slots, is_credential_rejection};

    /// Builds an account whose discovery profile is also its switcher identity.
    fn test_account(index: usize, identity: Identity) -> Option<Account> {
        let slot_profile = identity.profile.clone();
        Account::new(index, identity, slot_profile)
    }

    #[test]
    fn a_page_id_makes_the_profile_identity_stable_across_account_slots() {
        let identity = Identity {
            profile: Profile {
                name: "Listener".to_owned(),
                email: Some("listener@example.test".to_owned()),
                thumbnails: Vec::new(),
            },
            page_id: Some("page-7".to_owned()),
        };
        let first = test_account(2, identity.clone()).unwrap();
        let second = test_account(5, identity).unwrap();

        assert_eq!(first.id(), second.id());
        assert!(first.id().starts_with("ytp1-"));
        assert!(!first.id().contains("page-7"));
    }

    #[test]
    fn an_email_makes_a_stable_opaque_profile_identity() {
        let account = test_account(
            1,
            Identity {
                profile: Profile {
                    name: "Listener".to_owned(),
                    email: Some("Listener@Example.test".to_owned()),
                    thumbnails: Vec::new(),
                },
                page_id: None,
            },
        )
        .unwrap();

        assert!(account.id().starts_with("ytp1-"));
        assert!(!account.id().contains("listener@example.test"));
        assert_eq!(
            account.id(),
            test_account(
                4,
                Identity {
                    profile: Profile {
                        name: "Renamed Listener".to_owned(),
                        email: Some("listener@example.test".to_owned()),
                        thumbnails: Vec::new(),
                    },
                    page_id: None,
                },
            )
            .unwrap()
            .id(),
        );
    }

    #[test]
    fn a_mutable_display_name_is_not_a_profile_identity() {
        assert!(
            test_account(
                1,
                Identity {
                    profile: Profile {
                        name: "Listener".to_owned(),
                        email: None,
                        thumbnails: Vec::new(),
                    },
                    page_id: None,
                },
            )
            .is_none()
        );
    }

    #[test]
    fn canonical_profile_ids_deduplicate_the_same_account() {
        let profile = Profile {
            name: "Listener".to_owned(),
            email: Some("listener@example.test".to_owned()),
            thumbnails: Vec::new(),
        };
        let found = accounts_for_slots(&[], &[(0, profile.clone()), (1, profile)]);

        assert_eq!(found.len(), 1);
    }

    #[test]
    fn each_profile_keeps_the_slot_that_owns_it() {
        let first = Identity {
            profile: Profile {
                name: "First Listener".to_owned(),
                email: Some("first@example.test".to_owned()),
                thumbnails: Vec::new(),
            },
            page_id: Some("page-first".to_owned()),
        };
        let second = Identity {
            profile: Profile {
                name: "Second Listener".to_owned(),
                email: Some("second@example.test".to_owned()),
                thumbnails: Vec::new(),
            },
            page_id: Some("page-second".to_owned()),
        };
        let found = accounts_for_slots(
            &[first.clone(), second.clone()],
            &[(0, first.profile.clone()), (1, second.profile.clone())],
        );

        assert_eq!(found.len(), 2);
        assert_eq!(found[0].index, 0);
        assert_eq!(found[1].index, 1);
        assert_eq!(found[0].id(), test_account(0, first).unwrap().id());
        assert_eq!(found[1].id(), test_account(1, second).unwrap().id());
    }

    #[test]
    fn indistinguishable_profiles_are_not_guessed_into_a_slot() {
        let first = Identity {
            profile: Profile {
                name: "Listener".to_owned(),
                email: Some("listener@example.test".to_owned()),
                thumbnails: Vec::new(),
            },
            page_id: Some("page-first".to_owned()),
        };
        let second = Identity {
            profile: first.profile.clone(),
            page_id: Some("page-second".to_owned()),
        };

        let profile = second.profile.clone();
        let found = accounts_for_slots(&[first, second], &[(0, profile)]);

        assert!(found.is_empty());
    }

    #[test]
    fn only_explicit_credential_rejections_are_recognized() {
        for reason in [
            "account/account_menu failed with status 401",
            "the request was not authenticated",
            "cookies have no SAPISID",
            "account menu has no active account",
            "accounts list has no accountItem",
        ] {
            assert!(
                is_credential_rejection(&anyhow::anyhow!(reason)),
                "expected an explicit rejection: {reason}"
            );
        }

        assert!(!is_credential_rejection(&anyhow::anyhow!(
            "account/account_menu failed with status 403"
        )));
        assert!(!is_credential_rejection(&anyhow::anyhow!(
            "error sending request"
        )));
    }

    #[test]
    fn transport_trouble_wins_over_an_untyped_credential_marker() {
        for reason in [
            "status 401: request timed out",
            "not authenticated: service unavailable",
            "cookies have no SAPISID: error sending request",
            "account menu has no active account: YouTube refuses requests from this network",
        ] {
            assert!(
                !is_credential_rejection(&anyhow::anyhow!(reason)),
                "expected transport trouble: {reason}"
            );
        }
    }

    #[test]
    fn a_typed_credential_rejection_stays_explicit() {
        let error = anyhow::Error::new(SignInFailure(SignInProblem::Credentials));

        assert!(is_credential_rejection(&error));
    }

    #[test]
    fn a_live_profile_must_match_the_selected_account() {
        let account = test_account(
            2,
            Identity {
                profile: Profile {
                    name: "Listener".to_owned(),
                    email: Some("listener@example.test".to_owned()),
                    thumbnails: Vec::new(),
                },
                page_id: Some("page-7".to_owned()),
            },
        )
        .unwrap();

        assert!(account.matches_profile(&UserProfile {
            id: "listener@example.test".to_owned(),
            display_name: "Listener".to_owned(),
            avatar: None,
        }));
        assert!(!account.matches_profile(&UserProfile {
            id: "Listener".to_owned(),
            display_name: "Listener".to_owned(),
            avatar: None,
        }));
        assert!(!account.matches_profile(&UserProfile {
            id: "other@example.test".to_owned(),
            display_name: "Other Listener".to_owned(),
            avatar: None,
        }));
    }

    #[test]
    fn a_no_email_slot_uses_the_name_for_the_live_profile_fallback() {
        let account = Account::new(
            2,
            Identity {
                profile: Profile {
                    name: "Listener".to_owned(),
                    email: Some("switcher@example.test".to_owned()),
                    thumbnails: Vec::new(),
                },
                page_id: Some("page-7".to_owned()),
            },
            Profile {
                name: "Listener".to_owned(),
                email: None,
                thumbnails: Vec::new(),
            },
        )
        .unwrap();

        assert!(account.matches_profile(&UserProfile {
            id: "Listener".to_owned(),
            display_name: "Listener".to_owned(),
            avatar: None,
        }));
        assert!(!account.matches_profile(&UserProfile {
            id: "switcher@example.test".to_owned(),
            display_name: "Listener".to_owned(),
            avatar: None,
        }));
    }

    #[test]
    fn account_lookup_never_falls_back_to_another_profile() {
        let account = test_account(
            2,
            Identity {
                profile: Profile {
                    name: "Listener".to_owned(),
                    email: Some("listener@example.test".to_owned()),
                    thumbnails: Vec::new(),
                },
                page_id: Some("page-7".to_owned()),
            },
        )
        .unwrap();
        let account_id = account.id();
        let accounts = vec![account];

        assert!(account_by_id(&accounts, &account_id).is_some());
        assert!(account_by_id(&accounts, "ytp1-different").is_none());
    }
}
