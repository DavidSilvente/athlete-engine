# Plain forms first, htmx only where a partial update earns its keep

**Status: superseded by [ADR 0009](0009-react-spa-over-a-json-api.md).** No page is rendered on the server any more, and Thymeleaf and htmx are gone from the build.

ADR 0003 makes the PWA server-rendered with Thymeleaf + htmx. We read that as: every page works as plain HTML forms with POST-then-redirect, and htmx is added to a page only where swapping part of it is clearly better than a full reload. A log or a skip on a Session occurrence page changes the status, the forms and the Adjustments, which is most of the page, so a full reload costs nothing there and plain forms stay. Invalid input or a conflict re-renders the whole page with the message and the values entered (see #47), not a plain-text error.

## Considered options

- **htmx on every form (the literal reading of ADR 0003)**: each page needs both a fragment response and a full-page fallback, doubling the templates and tests for pages that change almost entirely anyway.
- **Drop htmx altogether**: loses cheap partial updates where they do help, such as accepting or rejecting one Adjustment in a list (#6).

## Consequences

- New pages start as plain forms. Adding htmx to one is a local choice made where it helps, and the plain form stays as the fallback.
- htmx stays a dependency, loaded only by the pages that use it.
- Error handling is server-rendered: controllers re-render the page with the message instead of returning bare error bodies.
