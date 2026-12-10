# Single-Athlete protection is a form login with one configured credential

The MVP serves one Athlete, but it is deployed on a public PaaS URL and holds their training data, so it needs some protection. "No login" in the original scope (issue #1) meant no accounts: no sign-up, no user table, no password reset. It did not mean no sign-in. The app is protected by Spring Security form login against one credential supplied by environment variables (`APP_USERNAME`, `APP_PASSWORD`, which may be `{bcrypt}`-encoded), with remember-me so the Athlete signs in once per phone and the installed PWA stays usable at the gym. The app refuses to start without the credential.

## Considered options

- **HTTP Basic**: simpler, but the browser's native credentials dialog works badly in an installed PWA and has no "remember me".
- **No protection / secret URL**: rejected, because training data would be reachable by anyone with the link.
- **Accounts with registration**: out of MVP scope. The data model is multi-athlete ready, so this can replace the single credential later without touching the engine.

## Consequences

- The PWA manifest, icons, static webjars and `/actuator/health` are public so the PWA can install and the PaaS can run health checks; everything else requires sign-in.
- Rotating `APP_REMEMBER_ME_KEY` signs the Athlete out on every device.
