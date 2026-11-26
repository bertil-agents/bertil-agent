# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project status

This project is called **Bertil Agent** (Java package `bertil.agent`). It is a Java 17 web server (Undertow) that wraps the Claude Code CLI, so a web client can send it prompts and read the answers. The idea is that each wrapper runs inside its own Docker container, possibly many containers side by side, inside the organization. It is a working proof of concept and still **work in progress**. The code was moved over from an older project and cleaned of dead code, so keep it lean:
don't add classes or methods "for later". The utility facades in `utils/` (`StringUtil`, `FileUtil` and so on) are the exception: they keep methods nobody calls yet, so don't prune them.

## Build & run

There is no build tool (no Maven or Gradle):

- language level JDK 17
- sources in `src/`, compiled output in `out/` (gitignored)
- dependency jars checked in under `libs/<name>/` (`undertow` with its runtime dependencies, `apache_commons_lang3`, `apache_commons_io`, `gson`), each folder with its libraries' license files next to the jars. Every jar in every folder must be on the classpath, so a new folder must be added to the classpath wherever it is listed (the README's build commands, the release build) and to the README's dependency table.

**Releases:** a release is one fat jar in `releases/`: the compiled classes plus every library jar extracted into it, with `releases/META-INF/MANIFEST.MF` setting `Main-Class: bertil.agent.Main`. Each release is checked in as `releases/bertil_agent_<VERSION>.jar`, named after `Main.VERSION` (a plain integer: `2` is `bertil_agent_2.jar`), and runs with `java -jar`.

There are no tests and no linter.

To compile everything (Linux and macOS separate the classpath with `:`, Windows with `;`; `-encoding UTF-8` is required on Windows):

```sh
CP="libs/undertow/*:libs/apache_commons_lang3/*:libs/apache_commons_io/*:libs/gson/*"
javac -encoding UTF-8 -d out -cp "$CP" $(find src -name "*.java")
```

To run it, set the required `BERTIL_AGENT_*` environment variables (see Startup below) and start `java -cp "out:$CP" bertil.agent.Main` from the repository root, where `claude-settings.json` is.

Exercising the endpoints (every request needs the Bearer token and an `rid` query parameter holding any UUID):

```sh
U="localhost:8080/?rid=3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11&method="
A="Authorization: Bearer <BERTIL_AGENT_WEBSERVER_AUTH_TOKEN>"
curl -H "$A" "${U}status"                                       # poll until "status":"CLAUDE_IDLE"
curl -H "$A" -X POST -d '{"text":"Reply with just pong"}' "${U}input"
curl -H "$A" -X POST "${U}output"                               # {"responses":[...,{"result":"pong",...}]} once the status is back to CLAUDE_IDLE
```

Every `claude` run uses real usage: an API key's credit, or the machine's Claude login when no key is set. Keep test prompts tiny.

## Coding conventions

- **POJOs and dependency injection:**
    - Write plain Java classes without frameworks or annotations.
    - A class gets everything it depends on (services, `Configuration`, and so on) through its constructor and keeps it in `private final` fields. It never creates its own dependencies and never reaches for static or global state.
    - All wiring happens in `Main`.
- **Comments:** every important method and block of logic gets a short, one-sentence comment that says what it is for.
    - Use `//` comments, not Javadoc (`/** ... */`).
- **Abbreviations:** write abbreviations in capital letters in names, for example `sessionID`, `durationMS`, `JSONUtil` and `getWebserverCORSAllowedOrigin`.
    - At the start of a lowerCamelCase name, the abbreviation is all lowercase instead, for example `json` or `rid`.
- **Wrap third-party code:** we prefer our own wrapper and facade classes around third-party libraries.
    - If we have a facade for something, use it. For example, call `StringUtil`, `ArrayUtil`, `FileUtil` and `JSONUtil` rather than `StringUtils`, `ArrayUtils`, `FileUtils` or `Gson`.
    - Not everything needs a facade. Adding one, or adding a method to an existing one, is encouraged but not required.
- **Building strings:** start with an empty string and append one piece per line with `+=` (`String text = ""; text += "...";`), rather than one long expression chained with `+` across lines. When the pieces are lines, each one ends with `\n` (the last one included); never start a piece with `\n`.
- **Environment variables:** every variable Bertil itself reads starts with `BERTIL_AGENT_`, for example `BERTIL_AGENT_WEBSERVER_PORT` and `BERTIL_AGENT_MODEL_NAME`. Variables that only other tools or the startup commands read keep their own names, for example `ANTHROPIC_API_KEY` (read by `claude`), `GH_TOKEN` (read by `gh`) and `ATLASSIAN_EMAIL` and `ATLASSIAN_TOKEN` (used as `$NAME` in a startup command).
- **CLI arguments:** use the long argument names when building `claude` commands (`--print`, not `-p`).
- **Examples:** this is an open-source project, so code, comments, examples and docs use only generic placeholders (`example-org/example-repo`, `example.atlassian.net`, `https://app.example.com`), never the names of a real organization, repository or site.

## Architecture

### Startup (`Main`)

`Main` wires everything by hand, in this order:

1. Generate a `sessionID` (`<currentTimeMillis>_<UUID>`), which names the session log file.
2. Create `LogService(sessionID)`, then `CurrentGlobalStatus` (status `INITIALIZING`).
3. Create `Configuration` from `EnvironmentVariablesService`. `BERTIL_AGENT_WEBSERVER_PORT`, `BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN`, `BERTIL_AGENT_WEBSERVER_AUTH_TOKEN`, `BERTIL_AGENT_DESCRIPTION` (a short text saying what this agent is for, shown by `method=status`), `BERTIL_AGENT_MODEL_NAME` and `BERTIL_AGENT_MODEL_EFFORT` (the one model and effort every `claude` run uses, the startup check included) are required (it throws `BackendException` when one is missing or invalid); `BERTIL_AGENT_INITIAL_PROMPT` and
   `BERTIL_AGENT_STARTUP_COMMAND_1` up to `BERTIL_AGENT_STARTUP_COMMAND_50` (run in number order; every number is checked, so a missing one is skipped and gaps are fine) are optional.
4. Create `ProcessService`, then `ClaudeCodeInstance` (model name and effort from `Configuration`, max turns and max budget per prompt, hardcoded in `Main` as `1000` and `100.0` USD, and the `claude-settings.json` path), then `EndpointsService` and `WebServerService`.
5. Start the web server, run the startup commands, then call `claudeCodeInstance.start()`.

The version string is `Main.VERSION`.

### Server status (`status/`)

`CurrentGlobalStatus` holds one `ServerStatus` in an `AtomicReference` and logs every change:

```
INITIALIZING ─► INITIALIZING_STARTUP_COMMANDS ─► CLAUDE_STARTING ─┬─► CLAUDE_IDLE ◄──► CLAUDE_WORKING
                                                                  └─► CLAUDE_FAIL
```

- `Main` sets `INITIALIZING_STARTUP_COMMANDS` while it runs the `BERTIL_AGENT_STARTUP_COMMAND_x` commands, the per-container setup (installing a tool, cloning repositories, logging in to `gh` or `acli`). With none set, it is skipped and the status goes straight to `CLAUDE_STARTING`.
    - Each command runs once, in number order, through `ProcessService.execShell`, and its stdout and stderr are logged together. The command line goes to `sh` on stdin, not as a `sh -c` argument, because on Windows Java mangles double quotes inside process arguments.
    - A failed command (non-zero exit) is logged and the next one still runs. A step that depends on another is chained with `&&` inside one command.
    - Secrets such as `GH_TOKEN`, `ATLASSIAN_TOKEN` or `ATLASSIAN_EMAIL` are plain environment variables that the commands reference as `$NAME`. The shell expands them, so the log shows only the names. They are not in `Configuration`, and a command must never contain a secret's value itself, since the full command line is logged. Its output is logged too, so a command must not print a secret either.
    - Bertil logs no tool versions itself. The first command usually prints them, joined with `;` rather than `&&` so a missing tool doesn't hide the others. `java --version` goes last, since the last tool's exit code is the command's result and Java is always there. The session log then shows exactly what the agent ran with.
    - In Docker they usually come from an `--env-file`, one `NAME=value` per line, for example:

      ```
      BERTIL_AGENT_STARTUP_COMMAND_1=cat /etc/alpine-release; node --version; git --version; gh --version; acli --version; claude --version; java --version
      BERTIL_AGENT_STARTUP_COMMAND_2=apk add --no-cache ffmpeg
      BERTIL_AGENT_STARTUP_COMMAND_3=gh auth setup-git && gh repo clone example-org/example-repo /agent/repos/example-repo
      BERTIL_AGENT_STARTUP_COMMAND_4=printf '%s' "$ATLASSIAN_TOKEN" | acli jira auth login --token --email "$ATLASSIAN_EMAIL" --site example.atlassian.net
      ```
- `ClaudeCodeInstance.start()` sets `CLAUDE_STARTING` and checks that Claude works, on the configured model and effort. With `BERTIL_AGENT_INITIAL_PROMPT` set, it sends that prompt as the first message of the real conversation (its session is kept and its response is the first entry in `method=output`, and the status stays `CLAUDE_STARTING` for as long as it takes). Without it, it runs a tiny check prompt in a throwaway session. A run that reports `is_error`, the initial prompt included, counts as a
  failure. Success sets `CLAUDE_IDLE`. Failure (wrong key, no login, no network, `claude` not on the PATH, unknown model) logs the error and sets `CLAUDE_FAIL`; the server keeps running so `method=status` can show it.
- `ClaudeCodeInstance.input()` claims Claude with `compareAndSet(CLAUDE_IDLE, CLAUDE_WORKING)`, so only one prompt ever runs at a time. In any other status it throws a `ControlledException`, which becomes HTTP 400.
- The background prompt thread sets `CLAUDE_IDLE` again when the prompt finishes, even when it fails.
- Only `Main` and `ClaudeCodeInstance` change the status; endpoints only read it.

### Claude Code wrapper (`claude/`)

`ClaudeCodeInstance` runs the `claude` CLI (which must be on the PATH) once per prompt through `ProcessService`:

- **Command:** `claude --print --output-format json --model … --effort … --max-turns … --max-budget-usd … --settings claude-settings.json --setting-sources project --permission-prompts none [--resume <sessionID>]`.
- **Input and output:** the prompt goes in on stdin, so it needs no argument escaping. The JSON it prints is parsed into `ClaudeCodeResponse` by `JSONUtil.parseSnakeCase`, which maps `session_id` to `sessionID` and so on.
- **Conversation:** it keeps Claude's `session_id` and passes `--resume` on the next prompt, so one instance is one conversation.
- **Asynchronous prompts:** `input(text)` returns right away; a background thread runs the prompt and appends its `ClaudeCodeResponse` to a list, read with `getResponses()`. Every prompt in the conversation (the initial prompt included, the health check not) adds exactly one response, stamped with `generatedUTC` when we received it. A run that printed no JSON (crash, `claude` missing) is added as a failed response made by us (`ClaudeCodeResponse.failed`), with the exception message in `errors`.
- **Exit codes:** a failed run (for example `error_max_turns`) exits with code 1 but still prints JSON, so the exit code is not checked (`ProcessService.exec(..., failOnExitCode=false)`). `is_error` decides, and `errors` holds the reason.
- **Totals:** `turns` and `cost` are added up over every run, the startup check included. Claude Code reports both per run, even with `--resume`. The cost is Claude Code's own estimate; on a Pro login it is usage, not money charged.
- **Permissions:** they live in `claude-settings.json` in the repo root, the default that ships with Bertil (a deployment can replace it). `--setting-sources project` skips the user's personal settings, so only that file's rules apply.
    - It uses auto mode (`"defaultMode": "auto"`): a classifier checks every action before it runs and blocks risky ones (reading or sending credentials, destructive git, writes to external systems), while ordinary work runs without asking. Nobody can answer a permission prompt, so a blocked action is denied and listed under `permission_denials` in the `Raw response:` log line.
    - Bash and the container's tokens (`GH_TOKEN` and so on) are reachable from the same shell, so the file deliberately has no broad allow rules such as `Bash` or `WebFetch`: an allow rule skips the classifier. Only `Read`, `Glob` and `Grep` are allowed outright, and bypass mode is disabled.
    - Those three skip the classifier, so a `Read` deny rule (deny rules win over everything) keeps it away from Claude's own login, `~/.claude/.credentials.json` (in a rule, `~/` is the home directory).
    - `autoMode.environment` tells the classifier where it runs: a dedicated container, credentials as environment variables, and the repositories cloned at startup as the trusted repos (by default it trusts only the git repository in its working directory, which for Bertil is its own folder). Setting `environment` replaces the whole default list, so the file carries all of it; `claude --settings "$PWD/claude-settings.json" --setting-sources project auto-mode config` prints what is in effect. A deployment adds its own GitHub org, internal domains and CLIs there.
- **Authentication:** Bertil does not handle the API key. The `claude` process inherits Bertil's whole environment, so when `ANTHROPIC_API_KEY` is set (for example in the Docker `--env-file`), Claude Code reads it directly. It never appears as an argument, so it stays out of the process list and the log.
    - A set key always wins over the machine's own login. A wrong key fails with "Invalid API key" and does not fall back.
    - When no key is set (or it is blank), Claude Code uses the machine's own login, for example a personal Claude plan on a developer machine. On a server without a login, the startup check fails with `CLAUDE_FAIL`.
    - `--bare` would force API-key-only auth, but it is deliberately not used: it also skips CLAUDE.md, hooks, skills and some tools.

### Web layer (`web/`)

- **Deployment:** the server will run in a Docker container inside the organization, and only gets prompts the organization generates itself. So it listens on `0.0.0.0`, which it must: Docker forwards published ports to the container's network interface, not its loopback. Who can connect is decided by how the port is published (for example `-p 127.0.0.1:8080:8080`, or no `-p` on a shared Docker network).
- **CORS:** `BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN` is one exact origin, such as `https://app.example.com`, matched with `equals`. It must start with `http://` or `https://`, so `*` (any origin) is rejected at startup. An origin includes the port, so a page on `http://localhost:5173` needs exactly that value. `Access-Control-Allow-Headers` lists `Authorization`, so browsers can send the token.
- **Authentication:**
    - Every request except `OPTIONS` (CORS preflight, which browsers send without credentials) and `/robots.txt` needs `Authorization: Bearer <BERTIL_AGENT_WEBSERVER_AUTH_TOKEN>`. Without it, the request gets `401` with `WWW-Authenticate: Bearer`.
    - The check runs in `WebServerService.isAuthorized`, before the body is read. It compares with `MessageDigest.isEqual`, so the token can't be guessed from response times, and it never logs the token.
    - Because a cross-site page can't add the header without a preflight, the token also blocks prompts started by a random website.
- **Request handling** (`WebServerService.handleRequest`):
    - It dispatches off the Undertow I/O thread and calls `startBlocking()`.
    - It answers `OPTIONS` (CORS) and `/robots.txt` directly.
    - Everything else is routed by the `method` query parameter to an `AbstractEndpoint` registered in `EndpointsService`, and needs a valid `rid` (UUID) query parameter.
- **Endpoints** read from `RequestData` (query parameters and a JSON-object post body) and must send exactly one response through `ExchangeOutput`.
- **POST and JSON:** new endpoints use POST with a JSON body. They check `connectionData.getRequestMethod()` themselves and throw a `ControlledException` for anything else.

| `method` | Request              | Response                                                                                                                                                                                                                                                                                                                                                          |
|----------|----------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `status` | GET or POST          | `{"version", "description", "modelName", "modelEffort", "initialPrompt", "status", "started", "turns", "cost"}`, all strings                                                                                                                                                                                                                                      |
| `input`  | POST `{"text": ...}` | `{"status": "CLAUDE_WORKING"}` right away; 400 unless the status is `CLAUDE_IDLE`                                                                                                                                                                                                                                                                                 |
| `output` | POST                 | `{"responses": [...]}`: every response in the conversation, oldest first; `[]` before the first. Each has `generated`, `input` (the prompt it answers), `type`, `subtype`, `isError`, `result`, `sessionID`, `turns`, `durationMS` and `cost` as strings (missing ones are `""`) and `errors` as a list. A client knows a new answer arrived when the list grows. |
| `uptime` | any                  | `ok`                                                                                                                                                                                                                                                                                                                                                              |

### Errors and logging

- **`BackendException`** (checked) is the general error type. It carries a `metadata` map (`addMetadata`) that `LogService.exception(...)` prints.
- **`ControlledException extends BackendException`** is an expected, user-facing error; the web layer turns it into HTTP 400 with its message. Any other `BackendException` or `Throwable` is logged and becomes HTTP 500.
- **`LogService.log(Class, msg)`** writes timestamped UTC lines to stdout and appends every line, exceptions included, to `logs/<sessionID>.txt` (`logs/` is in `.gitignore`). If that file can't be written, the error goes to stderr only.
- **`ProcessService.exec(...)`** logs `Running command:` with the full command line (arguments containing spaces are quoted). The environment and stdin, where the prompt goes, are never logged.
- **What `ClaudeCodeInstance` logs:**
    - `INPUT:` and `OUTPUT:` for every prompt sent through `input()`.
    - `Raw response:` with the full JSON of every `claude` run, including the startup check. The initial prompt is logged as `INPUT (initial prompt):` with its `OUTPUT:`; the plain health check gets no `INPUT:` or `OUTPUT:` entries.
- **Dates:** `DateUtil.nowUTC()` is always UTC.
