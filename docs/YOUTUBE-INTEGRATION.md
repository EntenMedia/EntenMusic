# YouTube and YouTube Music integration

EntenMusic uses official Google/YouTube interfaces only.

## Implemented foundation

- Read-only YouTube Data API v3 client for German-region video search.
- Listing the connected user's own playlists and loading their playlist items.
- Least-privilege OAuth scope request: \`youtube.readonly\`.
- Playback hand-off to the official YouTube Music app, with the official YouTube app as an installation fallback.
- Bounded HTTP response size and connect/read timeouts.

## Playback boundary

The YouTube Data API is a metadata and playlist API, not a YouTube Music streaming API. It does not provide raw audio streams or an unrestricted third-party playback interface. EntenMusic therefore does not extract streams, imitate a modified YouTube client, or bypass YouTube advertising and account entitlements. Selected YouTube results are opened in the official YouTube Music app where available, so provider playback rules and account benefits remain in force.

Local audio and web radio continue to use EntenMusic's Media3 playback service. They are separate source types and are not represented as YouTube playback.

## Setup still required

A Google Cloud project must enable YouTube Data API v3 and configure an Android OAuth client for application ID \`de.entenmedia.entenmusic\`. The client configuration and signing certificate fingerprints must be supplied by the project owner; credentials are not embedded in source control. Public search requires an API key or another supported authorization method. Playlist access requires the user to grant the read-only scope.
