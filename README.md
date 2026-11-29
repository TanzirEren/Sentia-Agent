# Sentia (v0.0.7) — Phase 1 + 2A + 2B + 2C

Mobile AI agent app. Package: `com.sentia.ai.app`. Java + XML, Material 3, min SDK 24.

## What is in 1A

- Chat screen with streaming replies (SSE), typing indicator, stop button
- Markdown output: headings, lists, tables, task lists, links, code blocks with copy button and syntax highlight
- Long-press a message: copy, regenerate, edit and resend, share, select text, save as prompt
- Chat box: auto-expanding input, + attach (photos, files, saved prompts), model picker, voice input, send/stop
- Chat history (Room): resume, rename, delete, search (titles and message text), grouped by date
- Providers: OpenAI-compatible (OpenRouter, OpenAI, Groq, DeepSeek, Gemini, Ollama, any custom URL) and Anthropic
- API keys encrypted with the Android Keystore
- Slim Hind Siliguri font (English and Bangla), light and dark themes, palette #FDFCF8 / #E3DBCC / #101010
- Signing + GitHub Actions build

## Added in 1B

- Settings page: AI providers, system prompt editor, theme, text size (with live preview), font weight,
  Markdown / syntax highlight / token count / model name / haptics / auto-scroll / Enter-to-send toggles,
  reply language, include date and time, custom temperature, max reply length, context size, voice language,
  export all chats (JSON or Markdown), saved prompts, clear attachment files, delete all chats,
  privacy policy, licenses, share, reset settings
- About: version, developer (Sh. Tanzir) and four links: Sentia Telegram, website, GitHub, developer Telegram
- AI Providers page: list with on/off switch per provider, add and edit in a full-height dialog
- 30 provider presets plus custom OpenAI-compatible and Anthropic-compatible
- Several API keys per provider, with automatic switch to the next key on HTTP 401, 402, 403 or 429
- Fetch models from the provider (GET /models), FREE tag, filter, select all / select free / clear,
  add model IDs by hand, per-model on/off

## Added in 1C

- Projects (folders) in the drawer: create, rename, delete (keep or delete chats), export as Markdown,
  start a new chat inside a project, per-project instructions sent with every chat in it
- Chat menu (three dots): rename, move to project, export (share as text, Markdown file, JSON file), delete
- Profile page: photo, name, role, about, languages, skills, interests, current projects, tone, answer style,
  custom instructions, on/off switch, preview of what the AI sees, import and export as JSON, clear.
  Saved on the phone and added to the system prompt. The empty chat screen greets you by name.
- Token page: current model, balance (OpenRouter and DeepSeek report it, others show the infinity icon),
  usage for today / 7 days / 30 days / all time, input and output split, replies and average per reply,
  7-day bar chart, usage by model, tokens in the open chat
- Database upgraded to version 2 with a migration, so existing chats are kept


## Fix in 0.0.4.1

- Chat text was almost invisible (about 1 sp). Cause: the settings rows share the same view ids, and when
  Settings was recreated (for example after changing the theme) Android copied one slider value into another,
  so the Text size slider got the Temperature value. Fixed: saved state is no longer shared between rows,
  values are saved only when the user moves a slider, and bad stored values are repaired automatically.
  The same protection was added to Profile fields, API key fields and the project files sheet.

## Added in 1D (v0.0.4)

- New brand: the S-prompt logo. App icon (adaptive, round, themed monochrome), animated splash screen
  (shell pops in, the prompt slides in, the cursor blinks, SENTIA in Poppins), logo on the empty chat
  screen and in the side menu. Logo colors follow the theme: ivory in dark mode, black in light mode.
- Projects rebuilt. Side menu: New chat, then Projects (opens the Projects page), then pinned projects
  with their icon, pinned chats, and the other chats grouped by date.
- Projects page: project cards with icon, description, chat and file counts, search, + to create.
  Create or edit dialog: name, description and one of 30 ready-made icons.
- Project page: Files box (txt, md, py and other text files), Instructions box, tools row
  (Memory, Commands, Plan first, Brief), context size, chats list (pinned first), New chat button,
  pin project, edit, export, delete. Chats can be pinned, renamed, moved or deleted here.
- 5 advanced project features:
  1. Smart file context: small file sets are sent in full; large sets are indexed and only the
     excerpts that match your question (BM25 ranking, offline) are sent.
  2. Project memory: notes the AI saves by itself (hidden tag) plus notes you write. Sent in every chat.
  3. Slash commands: 6 built-in (/plan /review /explain /fix /tests /summarize) and your own, with
     suggestion chips while you type / in a project chat.
  4. Plan-first mode: the AI proposes a short plan and waits for your OK before big tasks.
  5. Project brief: the AI summarizes the project from its chats; you choose whether to save it to memory.
- Pin chats from the side menu (three dots) as well.
- Room database version 3 with an exact migration 2 to 3 (new project columns and project_files table).
  Export your chats first (Settings > Export all chats) before updating.
- Fonts: Poppins (OFL) for the splash screen. See licenses/.

## Build

Push to GitHub and run the **Build Sentia APK** workflow, or open in Android Studio.
Signing steps are in `SIGNING.md`.

## Layout

```
app/src/main/java/com/sentia/ai/app/
  data/        SettingsStore, ProviderStore, PromptStore, SecureStore
  data/db/     Room: sessions, messages
  model/       Provider, ModelEntry, Attachment, SavedPrompt
  net/         OpenAiClient, AnthropicClient (SSE streaming)
  util/        BlockParser, SyntaxHighlighter, image/file helpers
  ui/          MainActivity, ChatViewModel, ChatAdapter, sheets, dialogs
```

## Licenses

Hind Siliguri font: SIL Open Font License (`licenses/OFL-HindSiliguri.txt`).
- Poppins font (splash screen): SIL Open Font License 1.1, see `licenses/OFL-Poppins.txt`

## Added in 2A (v0.0.5): workspace, file explorer, code editor

Sentia is still not an agent. 2A builds the base the agent will stand on: a safe workspace, the file tools
and a place to read and edit files by hand.

- **Workspace per project.** Files live inside the app (`files/workspaces/<project id>`). Create a blank one,
  import a folder (Storage Access Framework) or a ZIP. The Project page has a Workspace card (file count, size,
  Open, menu). Import into a non-empty workspace goes into a new sub folder, nothing is overwritten.
  Limits: 5000 files, 100 MB in total, 20 MB per file. A single top folder inside a ZIP is removed.
- **Safe file layer (`WorkspaceFs`).** Every file action goes through it: `..` is refused, symbolic links are
  refused, names are checked, saves are atomic (temp file, then rename), hidden folders (`.git`, `node_modules`,
  `build`, `.gradle`, ...) are left out unless you turn them on. UTF-8, BOM and CRLF are kept when you save.
- **Tool skeleton.** `Tool`, `ToolResult`, `ToolContext`, `ToolRegistry` and two read-only tools:
  `Read` (line numbers, offset and limit, big files are cut with a marker) and `ListDir` (depth 1 to 5).
  Settings > Developer > Tool tester runs them by hand.
- **File explorer.** Tree with expand and collapse, breadcrumb, name filter, new file or folder, rename, duplicate,
  move, delete, copy path, share, multi-select (zip and delete), recent files, show hidden. It is a full screen
  (Project page > Workspace > Open) and a right-side drawer in a project chat (Files button in the top bar).
- **Code editor** (Sora Editor behind `CodeEditorView`). Highlighting for Java, XML, HTML, CSS, JavaScript, JSON
  and Markdown, symbol bar, undo and redo, save with unsaved dot, find and replace (case, regex), go to line, word
  wrap, pinch to zoom the text, draft recovery, check for changes made outside the editor, large file warning
  (read-only option), image viewer with zoom, clear message for binary files.
- **Export.** Share the workspace (or selected items) as a ZIP, or save the ZIP to the phone.
- Settings: Code editor section (text size, word wrap, line numbers, tab size, font, hidden folders), Developer section.
- Database version 4 (migration 3 to 4: three new columns on `folders`, nothing removed).

New libraries: Sora Editor 0.23.4 (`editor`, `language-textmate`), core library desugaring (needed by Sora TextMate),
`androidx.documentfile`. Bundled: TextMate grammars (VS Code, MIT), JetBrains Mono (OFL).

Not verified on a device: everything in 2A. See the delivery notes for the exact checks that were run.

## Added in 2B (v0.0.6): the first agent loop (read-only tools)

In a project chat whose project has a workspace, the AI can now look at your files by itself.

- **Tool calling for both protocols.** OpenAI-style (`tool_calls`, works for OpenRouter, Groq, DeepSeek, Ollama,
  Gemini compat and others) and Anthropic (`tool_use` / `tool_result`). Streamed arguments are put together from
  pieces. Providers that send index 0 for every call, or no id at all, are handled. The protocol code is in
  `net/OpenAiProtocol` and `net/AnthropicProtocol`, separate from the network code.
- **Agent loop.** The model replies, asks for `Read` / `ListDir`, Sentia runs them, sends the results back and the
  model continues, until it answers. Limit: Settings > AI agent > Max tool rounds (default 12). When the limit is
  reached a message appears; Retry lets the AI go on.
- **Safe history.** A call is always sent together with its result. After Stop or a crash the broken part is repaired
  (`agent/HistoryBuilder`), because providers refuse a call without a result. Old tool results are shortened.
- **Errors go back to the model.** Unknown tool, bad JSON arguments, a missing file, a crash: the model gets the error
  text and can try again. Output over 30000 characters is cut with a marker. Stop answers the open calls
  ("cancelled") and ends the run.
- **Tool cards** in the chat: tool, short input (file path), status (running, ms, failed, not run). Tap to open input
  and output.
- **Tools on or off.** Settings > AI agent (all chats) and a **Tools** tag on every model in AI Providers (tap to turn
  tools off for models that do not support them). If a provider rejects tools, the error explains how to switch them off.
- Database version 5 (migration 4 to 5: five new columns on `messages`, nothing removed).
- Search ignores tool output.

Not in 2B: writing files, permission questions, diff (2C), loop guard for repeated identical calls (2D).
Not verified on a device: everything in 2B.

## Added in 2C (v0.0.7): the AI can change files (with your permission, a diff and Undo)

- **Write tools:** `Write`, `Edit` (old_string must match exactly and be unique, or replace_all), `MultiEdit`
  (all or nothing), `Delete`, `Move`, `Copy`, `CreateDir`. Plus `Glob` and `Grep` to find files and search inside them.
- **Dry run first.** Every write tool works out the exact change before anything is written (`Tool.plan`). A change that
  cannot work is never shown to you; the error goes straight back to the model. What you approve is what is written:
  if the file changed while you were deciding, the change is refused.
- **Safety rules:** a file must be read before it is edited or replaced; a file that changed since it was read must be
  read again; `.git` and Sentia's own folders are protected; binary files are not edited; line ends (CRLF) and BOM are kept;
  JSON and XML are checked after a change and the model is told if they broke; deleting more than 10 files is flagged
  and always asks.
- **Permission sheet:** tool, file, a diff preview, `+/-` numbers. Allow once, Always allow (per project), Deny, or Deny
  and tell the AI why. The sheet cannot be dismissed without an answer. Stop answers every open question with "no".
- **Mode chip** (project chats): Ask, Accept edits (edits and new files go through, delete and move still ask), Read only.
  Settings > AI agent has the same, the saved permissions (removable) and a diff word-highlight switch.
- **Diff screen:** unified and side by side, line numbers, word-level highlight, unchanged lines folded (tap to open),
  copy diff, open the file. The diff algorithm (Myers) is our own code, no library.
- **Undo:** the old file or folder is kept before each change. Undo button on every change card, a **changes chip** with the
  list of changes in the chat and **Undo all**. If a file was edited after the AI changed it, Undo asks before overwriting.
  Saved copies are limited to 50 MB per project (oldest are removed). Settings > AI agent > Clear undo data.
- Database version 6 (migration 5 to 6: one new column `changeJson` on `messages`).

Not in 2C: loop guard for repeated identical calls (2D), plan mode and the task list (Phase 3).
Not verified on a device: everything in 2C. The file logic, diff, undo and permission logic were tested on a plain JVM.
