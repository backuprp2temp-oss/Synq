/*
 * Android adaptation of crates/state/src/potoken.js.
 *
 * Expected behavior: expose window.sonoraPoToken(binding), find YouTube's obfuscated
 * `havuokmhhs-0.bevasrs.wpc` client (or any global holding an object with `wpc`), ask that
 * client for a minter, call `minter.mws({c: binding, mc: false, me: false})`, and report the
 * token through window.SonoraPoTokenBridge.deliver(binding, token, error). A failure is reported
 * with a non-empty error and no token.
 */
(function () {
  "use strict";

  var HOLDER = "havuokmhhs-0";
  var SLOT = "bevasrs";
  var PATIENCE_MS = 30000;
  var STEP_MS = 200;

  function message(error) {
    return error && error.message ? error.message : String(error);
  }

  function holding(name) {
    try {
      var value = window[name];
      if (!value || typeof value !== "object" || value.window === value) return null;
      for (var key in value) {
        var inner = value[key];
        if (inner && typeof inner.wpc === "function") return inner.wpc;
      }
    } catch (error) {
      // A cross-origin frame or a property getter may refuse to be read.
    }
    return null;
  }

  function client() {
    var holder = window[HOLDER];
    if (holder && holder[SLOT] && typeof holder[SLOT].wpc === "function") {
      return holder[SLOT].wpc;
    }
    var names = Object.getOwnPropertyNames(window);
    for (var at = 0; at < names.length; at += 1) {
      var found = holding(names[at]);
      if (found) return found;
    }
    return null;
  }

  function deliver(binding, token, error) {
    try {
      if (
        window.SonoraPoTokenBridge &&
        typeof window.SonoraPoTokenBridge.deliver === "function"
      ) {
        window.SonoraPoTokenBridge.deliver(binding, token || "", error || "");
      }
    } catch (bridgeError) {
      // The native helper may have gone away while the page was answering.
    }
  }

  function mint(binding) {
    if (!binding) {
      deliver("", "", "no binding to mint for");
      return;
    }
    var started = Date.now();

    function attempt() {
      var overdue = Date.now() - started > PATIENCE_MS;
      var made = client();
      if (!made) {
        if (overdue) {
          deliver(binding, "", "the page has no minting client");
          return;
        }
        window.setTimeout(attempt, STEP_MS);
        return;
      }

      Promise.resolve(made())
        .then(function (minter) {
          if (!minter || typeof minter.mws !== "function") {
            throw new Error("the minting client returned no minter");
          }
          return minter.mws({ c: binding, mc: false, me: false });
        })
        .then(function (token) {
          if (!token) throw new Error("the minting client returned nothing");
          deliver(binding, String(token), "");
        })
        .catch(function (error) {
          var why = message(error);
          if (why.indexOf("SDF:notready") >= 0 && !overdue) {
            window.setTimeout(attempt, STEP_MS);
            return;
          }
          deliver(binding, "", why);
        });
    }

    attempt();
  }

  try {
    Object.defineProperty(window, "sonoraPoToken", { value: mint });
  } catch (error) {
    // A page that already defined the name can still be driven by the fallback below.
  }
  if (typeof window.sonoraPoToken !== "function") {
    window.sonoraPoToken = mint;
  }
})();
