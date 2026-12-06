# Removed features

Code taken out of the app but kept here so it can come back. Nothing in this folder is compiled or shipped: Gradle only
builds `app/src/`. Each feature has its own folder with the files as they were, their tests, their build lines and a
README that says how to put it back.

| Folder | What | Removed in | Why |
|---|---|---|---|
| [`remote-tunnels/`](remote-tunnels/) | Remote access through your own tunnel address, the bore tunnel and the SSH tunnel (JSch) | beta75 (2026-12-06) | Owner: Tailscale is the practical way; "remove the others, but keep the codes safe in the repo" |
