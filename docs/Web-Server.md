The server includes a webserver, on port `web.server.port` (8080 by default), which serves the website and the experimental webclient.

## Webclient

The webserver is enabled by default. Once the game has loaded, `http://localhost:8080/play` opens in your default browser; login with any username and password to create a new account. The page is included in the release zip; when running from source generate it first with `./gradlew :web:site:run`. For better performance, use the [client.jar](https://github.com/GregHib/void-client/releases).

Set these in `game.properties`:

- `web.client.open=false` to open the page yourself instead.
- `web.server.enabled=false` to disable the webserver.

Both the webserver and automatic browser opening are disabled when CI is enabled through the environment (for example, `CI=true` or `CI=1`).

## Website API

The webserver can also expose account routes so a website's backend can create and manage accounts on the running server, without a restart or account reload.
They're protected by a single shared key, so they're for trusted server-side callers only, never a static site or browser.

1. Set `web.server.enabled=true` and `web.api.enabled=true` in `game.properties`.
2. Set `web.api.token` to a random secret of at least 32 characters (e.g. `openssl rand -hex 32`). Every request must send it as `Authorization: Bearer <token>`.
3. Block `/api/v1/accounts` on any public reverse proxy so only your backend can reach it.

|  Method  |                  Path                   |                 Body                 |                         Success                         |
|----------|-----------------------------------------|--------------------------------------|---------------------------------------------------------|
| `GET`    | `/api/v1/names/{name}`                  |                                      | `{"name","available"}`                                  |
| `GET`    | `/api/v1/accounts/{name}`               |                                      | `{"accountName","displayName","previousName","online"}` |
| `POST`   | `/api/v1/accounts`                      | `{"name","password","displayName"?}` | `201` + account                                         |
| `PUT`    | `/api/v1/accounts/{name}/password`      | `{"password"}`                       | `204`                                                   |
| `PUT`    | `/api/v1/accounts/{name}/name`          | `{"displayName"}`                    | account                                                 |
| `DELETE` | `/api/v1/accounts/{name}/offences/{id}` |                                      | `204`                                                   |

When creating, `name` is either a 1-12 character username (which is also the display name) or an email address, in which case `displayName` is required.
`{name}` in an `/accounts` path is always the account name, never a display name. Display names can't match another account's name, and `/names/{name}` checks whether a name is free as either. Changing a password logs the player out if they're online, and staff accounts (any rights) can only be changed in-game.
Bans, mutes and black marks are kept in the `offences` table of the database, and deleting one after an appeal ends its punishment and removes its black mark. Someone playing on another world is logged out first.
Errors use the api's `{"error": {"code", "message", "details"?}}` envelope: `400` `bad_request`, `401` `unauthorized` (missing or wrong key), `403` `forbidden` (creation disabled or a staff account), `404` `account_not_found`, `409` `name_taken`, `422` `validation_failed` (`details` names the `name`, `displayName` or `password` field), `429` `rate_limited` (with `Retry-After`), `503` `unavailable`.

Send the end user's address as `X-Forwarded-For` when creating accounts so `web.api.registration.maxPerIP` limits players rather than the caller:

```bash
curl -H 'Authorization: Bearer <token>' -H 'Content-Type: application/json' -H 'X-Forwarded-For: 203.0.113.9' \
  -d '{"name":"bob@example.com","password":"hunter22","displayName":"Bob"}' http://localhost:8080/api/v1/accounts
```

