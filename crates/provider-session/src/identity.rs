use std::fmt;

use serde::{Deserialize, Deserializer, Serialize, Serializer};

/// The service family that owns an account, such as YouTube or Subsonic.
#[derive(Clone, Debug, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct ProviderId(String);

impl ProviderId {
    /// Creates a provider id, rejecting an empty or padded value.
    pub fn new(value: impl Into<String>) -> anyhow::Result<Self> {
        let value = value.into();
        anyhow::ensure!(!value.trim().is_empty(), "a provider id cannot be empty");
        anyhow::ensure!(value == value.trim(), "a provider id cannot be padded");
        Ok(Self(value))
    }

    /// Returns the provider id as stored.
    pub fn as_str(&self) -> &str {
        &self.0
    }
}

impl fmt::Display for ProviderId {
    fn fmt(&self, formatter: &mut fmt::Formatter<'_>) -> fmt::Result {
        formatter.write_str(&self.0)
    }
}

impl Serialize for ProviderId {
    fn serialize<S>(&self, serializer: S) -> Result<S::Ok, S::Error>
    where
        S: Serializer,
    {
        serializer.serialize_str(&self.0)
    }
}

impl<'de> Deserialize<'de> for ProviderId {
    fn deserialize<D>(deserializer: D) -> Result<Self, D::Error>
    where
        D: Deserializer<'de>,
    {
        let value = String::deserialize(deserializer)?;
        Self::new(value).map_err(serde::de::Error::custom)
    }
}

/// One local installation of a provider account.
#[derive(Clone, Debug, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct AccountSlot(String);

impl AccountSlot {
    /// Creates an account slot, rejecting an empty or padded value.
    pub fn new(value: impl Into<String>) -> anyhow::Result<Self> {
        let value = value.into();
        anyhow::ensure!(!value.trim().is_empty(), "an account slot cannot be empty");
        anyhow::ensure!(value == value.trim(), "an account slot cannot be padded");
        Ok(Self(value))
    }

    /// Returns the account slot as stored.
    pub fn as_str(&self) -> &str {
        &self.0
    }
}

impl fmt::Display for AccountSlot {
    fn fmt(&self, formatter: &mut fmt::Formatter<'_>) -> fmt::Result {
        formatter.write_str(&self.0)
    }
}

impl Serialize for AccountSlot {
    fn serialize<S>(&self, serializer: S) -> Result<S::Ok, S::Error>
    where
        S: Serializer,
    {
        serializer.serialize_str(&self.0)
    }
}

impl<'de> Deserialize<'de> for AccountSlot {
    fn deserialize<D>(deserializer: D) -> Result<Self, D::Error>
    where
        D: Deserializer<'de>,
    {
        let value = String::deserialize(deserializer)?;
        Self::new(value).map_err(serde::de::Error::custom)
    }
}

/// The provider and account slot that together identify one account exactly.
#[derive(Clone, Debug, PartialEq, Eq, PartialOrd, Ord, Hash, Serialize, Deserialize)]
pub struct AccountKey {
    pub provider: ProviderId,
    pub slot: AccountSlot,
}

impl AccountKey {
    /// Creates an account key from its provider and slot.
    pub fn new(provider: ProviderId, slot: AccountSlot) -> Self {
        Self { provider, slot }
    }
}

impl fmt::Display for AccountKey {
    fn fmt(&self, formatter: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(formatter, "{}/{}", self.provider, self.slot)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn account_key_stays_structured_on_the_wire() {
        let key = AccountKey::new(
            ProviderId::new("youtube").unwrap(),
            AccountSlot::new("youtube").unwrap(),
        );

        let value = serde_json::to_value(&key).unwrap();
        assert_eq!(value["provider"], "youtube");
        assert_eq!(value["slot"], "youtube");
        assert_eq!(serde_json::from_value::<AccountKey>(value).unwrap(), key);
    }

    #[test]
    fn provider_and_slot_cannot_be_empty_or_padded() {
        assert!(ProviderId::new(" ").is_err());
        assert!(ProviderId::new(" youtube").is_err());
        assert!(AccountSlot::new("").is_err());
        assert!(AccountSlot::new("youtube ").is_err());
    }
}
