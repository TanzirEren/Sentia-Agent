Tag: v0.0.7
Title: Sentia 0.0.7 - The AI can edit your files, with permission, diff and Undo (Phase 2C)

New
- The AI can create, edit, delete, move and copy files in a project workspace, and find files (Glob) and text (Grep)
- Every change asks first: a bottom sheet shows the diff. Allow once, Always allow, Deny, or Deny with a reason
- Mode chip in project chats: Ask, Accept edits, Read only
- Diff screen: unified and side by side, word highlights, folded unchanged lines
- Undo for every change, a changes list with Undo all
- Settings > AI agent: mode, saved permissions, diff options, clear undo data

Safe by design
- The change you approve is exactly what is written. If the file changed meanwhile, it is refused
- A file must be read before editing. Exact-match edits only
- JSON and XML are checked after a change
- Deleting many files always asks

Notes
- Database upgraded to version 6. Export your chats before updating (Settings > Export all chats)
- Try it on a small test project first
