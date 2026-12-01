# YouTube and YouTube Music integration

EntenMusic uses official Google/YouTube interfaces only.

## Implemented foundation

- Read-only YouTube Data API v3 client for German-region music-category video search. Search uses strict SafeSearch filtering.
- In-app YouTube area with account connection, video search, listing the connected user's own playlists and loading playlist items.
- Search results, owned playlists and playlist items support the Data API's page tokens, with explicit user-triggered loading of further pages. Search pagination retains the same music-category and strict SafeSearch filters.
- Selected results open in the official YouTube Music app, with YouTube app/web fallback.
- YouTube account data is cleared when switching local profiles; access tokens are held in memory only. Disconnecting also attempts to revoke the Google authorization and clears the local token cache.
- Least-privilege OAuth scope request: \`youtube.readonly\`.
- Playback hand-off to the official YouTube Music app, with the official YouTube app as an installation fallback.
- Bounded HTTP response size and connect/read timeouts. API error reasons are translated into actionable messages for quota, API setup, playlist access and expired pagination.

## Playlist limitations

The official Data API's `playlists.list(mine=true)` returns user-created playlists owned by the authenticated channel. It does not enumerate every YouTube Music library item or all playlists saved from other channels. Google's documentation explicitly notes that Watch Later items cannot be listed through `playlistItems.list`; EntenMusic can therefore offer an official-app shortcut, but cannot display or import Watch Later contents through this API. YouTube Music-generated mixes and other special collections are likewise not promised unless an official supported endpoint exposes them.

## Playback boundary

The YouTube Data API is a metadata and playlist API, not a YouTube Music streaming API. It does not provide raw audio streams or an unrestricted third-party playback interface. EntenMusic therefore does not extract streams, imitate a modified YouTube client, or bypass YouTube advertising and account entitlements. Selected YouTube results are opened in the official YouTube Music app where available, so provider playback rules and account benefits remain in force.

Local audio and web radio continue to use EntenMusic's Media3 playback service. They are separate source types and are not represented as YouTube playback. Android Auto continues to browse EntenMusic local audio and radio; YouTube playback is handed to the official YouTube Music/YouTube app, which owns its own car integration.

## Setup still required

A Google Cloud project must enable YouTube Data API v3 and configure an Android OAuth client for application ID \`de.entenmedia.entenmusic\`. The client configuration and signing certificate fingerprints must be supplied by the project owner; credentials are not embedded in source control. Public search requires an API key or another supported authorization method. Playlist access requires the user to grant the read-only scope.
