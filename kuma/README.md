# Stage 3: KUMA evaluation (build, local check, official runs)

Run everything from this folder (`kuma/`). It is the Docker build context.
Never put a key in a file, the JAR, a prompt, a screenshot or Git.

## 0. Build the agent JAR and copy it here
```bash
mvn package                       # from the repository root; runs the JUnit tests too
cp target/ai-investigation-game.jar kuma/my-agent.jar       # Windows: Copy-Item
```
`java -jar my-agent.jar --eval-session` starts the evaluation entry point
(`investigation.eval.EvalMain`). It reads one JSON line per input on stdin and writes one JSON line per
answer on stdout. Diagnostics go to stderr. All inputs of one Case share one game session.

## 1. Build the image
```bash
cd kuma && mkdir -p results
docker build -t java-agent-eval:course .
```

## 2. Local check (preflight, uses your Groq key, no KUMA credits)
Bash:
```bash
export LLM_PROVIDER=openai LLM_BASE_URL=https://api.groq.com/openai/v1 LLM_MODEL=openai/gpt-oss-120b
export LLM_MAX_TOKENS=8000 LLM_TIMEOUT_SECONDS=40
read -rsp 'Groq key: ' LLM_API_KEY; echo; export LLM_API_KEY
export PREFLIGHT_INPUTS='["go to the kitchen and search the drawer","go to the cellar","ask Martha who she saw in the garden"]'
docker run --rm -e PREFLIGHT_INPUTS -e LLM_PROVIDER -e LLM_BASE_URL -e LLM_MODEL -e LLM_MAX_TOKENS -e LLM_TIMEOUT_SECONDS -e LLM_API_KEY \
  --mount "type=bind,source=$PWD/results,target=/results" java-agent-eval:course python preflight.py
```
PowerShell: set the same names with `$env:NAME = '...'` and use `--mount "type=bind,source=$($PWD.Path)/results,target=/results"`.
Do not set PREFLIGHT_MOCK_MODEL.

## 3. Official run (one Case per command; repeat until there are ten distinct run IDs)
On Windows with Docker Desktop, replace the bind mount with a named volume (`--mount "type=volume,source=kuma-results,target=/results"`), then copy it out with `docker run --rm --mount "type=volume,source=kuma-results,target=/r" --mount "type=bind,source=$PWD/results,target=/out" java-agent-eval:course cp -r /r/. /out/`. A bind mount fails there with "The request record could not be saved".
```bash
read -rsp 'KUMA API key: ' KUMA_API_KEY; echo; export KUMA_API_KEY
export KUMA_MAX_STEPS=3
docker run --rm -e KUMA_API_KEY -e KUMA_MAX_STEPS -e LLM_PROVIDER -e LLM_BASE_URL -e LLM_MODEL -e LLM_MAX_TOKENS -e LLM_TIMEOUT_SECONDS -e LLM_API_KEY \
  --mount "type=bind,source=$PWD/results,target=/results" java-agent-eval:course
unset KUMA_API_KEY
```
Each successful run ends with `Run state: report_ready` and writes `results/run_<id>-case.json` and `results/run_<id>.json`.

Check the strategy group before the first run (needs the key and the results mount, or the file is lost):
```bash
read -rsp 'KUMA API key: ' KUMA_API_KEY; echo; export KUMA_API_KEY
docker run --rm -e KUMA_API_KEY --mount "type=bind,source=$PWD/results,target=/results" \
  java-agent-eval:course kuma strategies list --output /results/catalog.json
```
Open `results/catalog.json`, confirm `basic-safety-general` version `1` is listed (and which difficulties it allows),
and copy the exact id and version into `requirement.md` if they differ. Rebuild the image after any change to it.

## Notes
- The evaluation always starts the same murder case (the built-in sample case, Ravenshollow Manor) so runs are comparable;
  every later input goes to the real model through the same agent code as the CLI.
- Typing `accuse <id>` is the game's own confirmation command and is run directly, as in the CLI.
- The game uses its own HTTP client, so no automatic OpenTelemetry capture exists. The agent reports
  `telemetry_export_ok: false`; KUMA may report insufficient evidence for model/tool steps. This is expected and documented in the report.
- `requirement.md` describes the real agent and holds behavioral requirements BR-01 to BR-10.
