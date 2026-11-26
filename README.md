# Bertil Agent

Bertil Agent turns the [Claude Code](https://claude.com/claude-code) CLI into an autonomous AI agent that other systems can talk to over HTTP. A Bertil Agent is one agent in its own container: it uses Claude Code as its engine, has a description, a model and one ongoing conversation, and exposes a small HTTP API so the rest of Bertil can give it work and read the results.

It is built for containerization (Docker or any other container platform) and for ephemeral agents: a container is started for one task or one purpose, set up by its startup commands, does its work and is thrown away. Many agents can run side by side, each in its own container, each with its own configuration.

Bertil Agent runs the Claude Code CLI itself (`claude --print`), not the Claude Agent SDK.

> **Status:** a working proof of concept, still in development. The API and configuration may change.

## How it works

At startup the agent prepares its container, checks that Claude Code works, and then waits for prompts. Every prompt continues the same conversation, and only one prompt runs at a time.

1. **Startup commands.** The commands in `BERTIL_AGENT_STARTUP_COMMAND_1` to `_50` run once, in number order, through `sh`. They do the per-container setup: installing a tool, cloning repositories, logging in to a CLI. A failed command is logged and the next one still runs.
2. **Claude check.** Claude Code is started once on the configured model and effort. With `BERTIL_AGENT_INITIAL_PROMPT` set, that prompt becomes the first message of the conversation; without it, a tiny health check runs instead.
3. **Prompts.** A client sends a prompt with `method=input`, polls `method=status` until the agent is idle again, and reads the answers with `method=output`.

The agent reports where it is through its status:

| Status                          | Meaning                                                                   |
|---------------------------------|---------------------------------------------------------------------------|
| `INITIALIZING`                  | The server is starting.                                                   |
| `INITIALIZING_STARTUP_COMMANDS` | The startup commands are running.                                         |
| `CLAUDE_STARTING`               | Claude Code is being checked, or is working on the initial prompt.        |
| `CLAUDE_IDLE`                   | Ready for a prompt.                                                       |
| `CLAUDE_WORKING`                | A prompt is running.                                                      |
| `CLAUDE_FAIL`                   | Claude Code did not work at startup. The server keeps running to show it. |

## Running

Bertil Agent is a plain Java 17 program with its dependencies checked in under `libs/`. It needs the `claude` CLI and `sh` on the `PATH`, and a way for Claude Code to authenticate. Deployed agents should use an API key (`ANTHROPIC_API_KEY`, from the Claude Console) or a supported cloud provider such as Amazon Bedrock or Google Vertex AI. A machine where `claude` is already logged in with a personal Claude plan works too, but only for your own local testing (see [Claude Code terms](#claude-code-terms)).

### Prebuilt releases

The `releases/` folder holds ready-to-use releases: one executable jar per version, named `bertil_agent_<version>.jar`. Each is a single self-contained file with every library packed inside, so it needs nothing but Java to start:

```sh
java -jar bertil_agent_2.jar
```

Like any other way of running it, it reads its configuration from the [environment variables](#environment-variables) and looks for `claude-settings.json` in its working directory.

### Building from source

To build and start it from the repository root instead (Linux or macOS; on Windows, separate the classpath with `;`):

```sh
CP="libs/undertow/*:libs/apache_commons_lang3/*:libs/apache_commons_io/*:libs/gson/*"
javac -encoding UTF-8 -d out -cp "$CP" $(find src -name "*.java")
java -cp "out:$CP" bertil.agent.Main
```

### Dependencies

Bertil Agent uses no build tool. Its dependencies are plain jars checked in under `libs/`, one folder per library, and every jar in every folder must be on the classpath, both to compile and to run. The commands above do that with one `libs/<folder>/*` entry per folder; when a folder is added, add it to the classpath too.

| Folder                       | Jars                                                                                                                                                  | Used for                     |
|------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------|
| `libs/undertow/`             | `undertow-core-2.4.1.Final`, `xnio-api-3.8.16.Final`, `xnio-nio-3.8.16.Final`, `jboss-logging-3.4.3.Final`, `jboss-threads-3.5.0.Final`, `wildfly-common-1.5.4.Final`, `wildfly-client-config-1.0.1.Final` | The HTTP server (Undertow and its runtime dependencies) |
| `libs/apache_commons_lang3/` | `commons-lang3-3.17.0`                                                                                                                                | String and array helpers     |
| `libs/apache_commons_io/`    | `commons-io-2.11.0`                                                                                                                                   | File helpers                 |
| `libs/gson/`                 | `gson-2.8.5`                                                                                                                                          | JSON                         |

All of them are under the Apache License 2.0; each folder holds the license file of its libraries next to the jars.

### Running in a container

Run it from the folder that holds `claude-settings.json`, since the agent looks for that file in its working directory. In a container image, put the program, `claude-settings.json`, Java, `sh`, the `claude` CLI and any tools the agent needs (`git`, `gh` and so on) into the image, and pass the configuration as environment variables, for example with Docker's `--env-file`.

Every prompt uses real Claude usage and is billed to whichever account Claude Code authenticates with.

## Environment variables

All configuration comes from environment variables. The ones Bertil Agent reads itself start with `BERTIL_AGENT_`; the server does not start when a required one is missing or invalid.

### Read by Bertil Agent

| Variable                                     | Required | Description                                                                                                                                         |
|----------------------------------------------|----------|-----------------------------------------------------------------------------------------------------------------------------------------------------|
| `BERTIL_AGENT_WEBSERVER_PORT`                | yes      | The port the HTTP server listens on.                                                                                                                |
| `BERTIL_AGENT_WEBSERVER_AUTH_TOKEN`          | yes      | The secret every request must send as `Authorization: Bearer <token>`.                                                                              |
| `BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN` | yes      | The one browser origin allowed to call the API, such as `https://app.example.com`. Must start with `http://` or `https://`; `*` is not allowed.     |
| `BERTIL_AGENT_DESCRIPTION`                   | yes      | A short text saying what this agent is for, shown by `method=status`.                                                                               |
| `BERTIL_AGENT_MODEL_NAME`                    | yes      | The model every Claude Code run uses: an alias such as `opus` or `sonnet`, or a full model name.                                                    |
| `BERTIL_AGENT_MODEL_EFFORT`                  | yes      | The effort every run uses: `low`, `medium`, `high`, `xhigh` or `max`, depending on the model.                                                       |
| `BERTIL_AGENT_INITIAL_PROMPT`                | no       | A first task, sent as the first message of the conversation at startup.                                                                             |
| `BERTIL_AGENT_STARTUP_COMMAND_1` … `_50`     | no       | Shell commands run once at startup, in number order. A missing number is skipped, so gaps are fine. Chain dependent steps with `&&` in one command. |

### Suggestions and ideas

These are not read by Bertil Agent itself. Claude Code and the tools in the container read them, or the startup commands use them as `$NAME`. Write a secret's name in a command, never its value: every command line and its output is logged.

| Variable                              | Read by                 | Use                                                                                                                         |
|---------------------------------------|-------------------------|-----------------------------------------------------------------------------------------------------------------------------|
| `ANTHROPIC_API_KEY`                   | `claude`                | Authenticates Claude Code; the way to authenticate a deployed agent. When set, it always wins over a machine login.         |
| `GH_TOKEN`                            | `gh`                    | Lets the agent use GitHub: clone repositories at startup, push branches and open pull requests.                             |
| `ATLASSIAN_EMAIL`, `ATLASSIAN_TOKEN`  | a startup command       | Logs the Atlassian CLI (`acli`) in to Jira, so the agent can read and update tickets.                                       |

An example `--env-file`:

```
BERTIL_AGENT_WEBSERVER_PORT=8080
BERTIL_AGENT_WEBSERVER_AUTH_TOKEN=<a long random secret>
BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN=https://app.example.com
BERTIL_AGENT_DESCRIPTION=Fixes small bugs in example-repo
BERTIL_AGENT_MODEL_NAME=opus
BERTIL_AGENT_MODEL_EFFORT=medium
BERTIL_AGENT_STARTUP_COMMAND_1=git --version; gh --version; claude --version; java --version
BERTIL_AGENT_STARTUP_COMMAND_2=gh auth setup-git && gh repo clone example-org/example-repo /agent/repos/example-repo
ANTHROPIC_API_KEY=<key>
GH_TOKEN=<token>
```

The first command logs the tool versions, so the log shows exactly what the agent ran with. They are joined with `;` so a missing tool doesn't hide the others.

## Endpoints

The API is one URL, with the operation chosen by the `method` query parameter. Every request needs the `Authorization: Bearer <token>` header and an `rid` query parameter holding any UUID, which identifies the request in the log. All values in the JSON responses are strings.

```sh
URL="http://localhost:8080/?rid=3f0c6a8e-1d1b-4c5e-9a0e-2b7c1f0d9a11&method="
AUTH="Authorization: Bearer <token>"
curl -H "$AUTH" "${URL}status"
curl -H "$AUTH" -X POST -d '{"text":"Reply with just pong"}' "${URL}input"
curl -H "$AUTH" -X POST "${URL}output"
```

| `method` | Request              | Response                                                                                                                                       |
|----------|----------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| `status` | GET or POST          | `version`, `description`, `modelName`, `modelEffort`, `initialPrompt`, `status`, `started`, and the conversation's total `turns` and `cost`.   |
| `input`  | POST `{"text": ...}` | `{"status": "CLAUDE_WORKING"}` right away; the prompt runs in the background. HTTP 400 unless the status is `CLAUDE_IDLE`.                      |
| `output` | POST                 | `{"responses": [...]}`: every answer in the conversation, oldest first. A client knows a new answer arrived when the list grows.               |
| `uptime` | any                  | `ok`                                                                                                                                           |

Each entry in `responses` has `generated` (when it arrived, UTC), `input` (the prompt it answers), `type`, `subtype`, `isError`, `result` (Claude's answer), `sessionID`, `turns`, `durationMS`, `cost` and `errors` (a list).

Expected errors, such as a prompt sent while the agent is busy, return HTTP 400 with a message; unexpected ones return HTTP 500.

## Security

A Bertil Agent runs an AI with a shell and whatever credentials its container holds, so its safety comes from three layers: who can reach the API, what Claude Code is allowed to do, and what the container itself can reach.

**Authorization.** Every request needs `Authorization: Bearer <BERTIL_AGENT_WEBSERVER_AUTH_TOKEN>`, or it gets HTTP 401 with `WWW-Authenticate: Bearer`. The only exceptions are CORS preflight (`OPTIONS`), which browsers send without credentials, and `/robots.txt`. The token is checked before the request body is read, compared in constant time, and never logged. Use a long random value and treat it like a password: whoever has it can make the agent do anything Claude Code may do.

**CORS.** Browsers may call the API only from the one origin in `BERTIL_AGENT_WEBSERVER_CORS_ALLOWED_ORIGIN`. An origin includes the port, so a page on `http://localhost:5173` needs exactly that value.

**Network.** The server listens on all interfaces (`0.0.0.0`), which it must inside a container. Who can connect is decided by how the port is published: `-p 127.0.0.1:8080:8080` only from the host, or no published port at all on a shared container network.

**Claude Code permissions.** `claude-settings.json` decides what Claude Code may do, and only that file applies: the machine's personal Claude settings are skipped. Nobody can answer a permission prompt, so the default file uses auto mode, where a classifier checks each action before it runs. Ordinary work runs on its own, and risky actions (reading or sending credentials, destructive git, writes to outside systems) are denied and logged.

The `claude-settings.json` in this repository is a default example: a reasonable starting point for an agent in a disposable container, not a finished policy. Customize it for each agent's job and environment:

- **`autoMode.environment`** describes the container to the classifier in plain text. Add your own repositories, GitHub org, internal domains and CLIs there. Setting it replaces the whole default list, so keep the entries you don't change. `claude --settings "$PWD/claude-settings.json" --setting-sources project auto-mode config` prints what is in effect.
- **`permissions.allow`** lists tools that skip the classifier. Keep it to read-only tools; allowing `Bash` or `WebFetch` would turn the check off for them.
- **`permissions.deny`** blocks things outright, even allowed tools. The default denies reading Claude Code's own login file; add the paths of any other credentials your container holds.
- **A narrower agent can be stricter:** an agent that only answers questions about code doesn't need `Edit`, `Write` or network access at all.

**Credentials.** Claude Code inherits the container's environment, so the agent can use every token it is given. Give each token the smallest scope the task needs. The auto mode classifier is a model, not a sandbox, so the token scopes and the container's network access are what actually limit the damage.

**Logs.** Every prompt, every answer, every command line and the full JSON of every Claude Code run are written to stdout and to `logs/<sessionID>.txt`. Treat the logs as being as sensitive as the conversations themselves.

## Claude Code terms

Bertil Agent does not include Claude Code: you install it yourself, and your use of it is governed by Anthropic's terms, not by this project's license. Read Anthropic's [legal and compliance page for Claude Code](https://code.claude.com/docs/en/legal-and-compliance) before deploying agents. In short, as of this writing:

- **Use an API key or a cloud provider for deployed agents.** Anthropic asks products and services built on Claude to use API key authentication, and does not allow routing requests through personal Free, Pro, Max or Ultra plan credentials on behalf of others. A personal plan login is meant for ordinary, individual use.
- **Shipping Claude Code inside something you distribute,** such as a published container image with `claude` preinstalled, requires agreeing to Anthropic's Commercial Terms of Service. The binary must not be modified, its built-in authentication methods must not be removed or disabled, and you may not resell or intermediate Claude usage for your users.
- **All use is subject to the [Anthropic Usage Policy](https://www.anthropic.com/legal/aup).**

Bertil Agent is an independent project. It is not made, endorsed or supported by Anthropic. Claude and Claude Code are trademarks of Anthropic.

## Contributing

All contributions are welcome and appreciated: bug reports, ideas, documentation and code.

Bertil Agent is meant to stay small and focused, though. A contribution might not be merged if it strays from the project's goal or makes it more bloated. That is no judgement of the idea itself. If you want to take Bertil Agent in your own direction, please fork it instead: the MIT License lets you do that freely.

For larger changes, open an issue first, so we can agree on the direction before you spend time on it. Code follows the conventions in [CLAUDE.md](CLAUDE.md): plain Java without frameworks, dependencies passed in through constructors and wired in `Main`, and a short comment on every important method.

## License

Bertil Agent is released under the [MIT License](LICENSE.md).

The third-party libraries checked in under `libs/` (Undertow and its dependencies, Apache Commons Lang and IO, and Gson) keep their own licenses, all Apache License 2.0.
