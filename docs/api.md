# Nhajc API

## 1. Endpoints

- Base path `/api/v1` on port 8080. **P** public, **U** bearer access token, **A** admin bearer access token. Errors use RFC 9457 `ProblemDetail`. Responses include `X-Request-ID`.
- Pagination defaults to `page=0` and `size=20` (10 for comments). Size must be 1–100. A page past the end returns `content: []` and `hasNext: false`.
- Multipart metadata goes in JSON part `data` and files in `file`. Images must be JPEG or PNG, up to 5 MiB and 40 million pixels. Artwork URLs expire after one hour.

### 1.1 Auth / user

| # | Method | Path | Access | Body | Returns | Notes |
|---|---|---|---|---|---|---|
| 1 | POST | `/auth/register` | P | `RegisterRequest` | 201 `AuthResponse` | Username 3–50 characters, no whitespace or `@`. Valid email up to 254 characters. Password 12–72 characters and at most 72 UTF-8 bytes. Duplicate username or email ignoring case returns 409. |
| 2 | POST | `/auth/login` | P | `LoginRequest` | `AuthResponse` | Username or email, case insensitive. Invalid credentials return 401. Access tokens last 15 minutes and refresh tokens last 30 days. |
| 3 | POST | `/auth/refresh` | P | `RefreshTokenRequest` | `AuthResponse` | Refresh tokens rotate on use. Reuse revokes the token family. |
| 4 | POST | `/auth/logout` | P | `RefreshTokenRequest` | 204 | |
| 5 | GET | `/users/me` | U | | `UserResponse` | |
| 6 | PUT | `/users/me` | U | multipart `ProfileRequest` | 200 `UserResponse` | Send `data={}`. Omitting `file` removes the avatar. |

### 1.2 Admin

| # | Method | Path | Access | Body | Returns | Notes |
|---|---|---|---|---|---|---|
| 7 | POST | `/admin/artists` | A | multipart `ArtistRequest` | 201 `IdResponse` | Optional avatar. |
| 8 | PUT | `/admin/artists/{id}` | A | multipart `ArtistRequest` | 204 | Omitting `file` keeps the avatar. |
| 9 | DELETE | `/admin/artists/{id}` | A | | 204 | Returns 409 while the artist is credited. |
| 10 | POST | `/admin/genres` | A | `GenreRequest` | 201 `IdResponse` | Duplicate name ignoring case returns 409. |
| 11 | PUT | `/admin/genres/{id}` | A | `GenreRequest` | 204 | Keeps the slug. Duplicate name ignoring case returns 409. |
| 12 | DELETE | `/admin/genres/{id}` | A | | 204 | Unlinks the genre from releases. |
| 13 | POST | `/admin/releases` | A | multipart `ReleaseRequest` | 201 `IdResponse` | Optional cover. |
| 14 | PUT | `/admin/releases/{id}` | A | multipart `ReleaseRequest` | 204 | Omitting `file` keeps the cover. |
| 15 | DELETE | `/admin/releases/{id}` | A | | 204 | Deletes its songs and dependent links. |
| 16 | PUT | `/admin/releases/{releaseId}/songs/{songId}` | A | `SongRequest` | 204 | Updates metadata for one published song. Keeps audio and track number. |
| 17 | DELETE | `/admin/releases/{releaseId}/songs/{songId}` | A | | 204 | Keeps the track numbers of the remaining songs. |
| 18 | PUT | `/admin/releases/{releaseId}/songs/order` | A | `ReorderSongsRequest { songIds: UUID[] }` | 204 | Send every published song ID in the final order. Invalid or duplicate IDs return 400. A stale set returns 409. |
| 19 | POST | `/admin/releases/{releaseId}/song-uploads` | A | multipart `file` only | 201 `SongUploadResponse { id: UUID, durationSeconds: int, expiresAt: Instant }` | Stages 16-bit FLAC, mono or stereo, up to 48 kHz, 200 MiB and 7200 seconds. Drafts expire after one hour. Returns 422 for unsupported encoding, 429 when both processing slots are busy, or 503 when processing is unavailable. |
| 20 | PUT | `/admin/releases/{releaseId}/song-uploads` | A | `SongUploadsRequest { songs: [{ id: UUID, title, description: string?, artistIds: UUID[] }], songIds: UUID[] }` | 204 | Publishes the caller's drafts and applies the full existing and new track order in one transaction. Draft metadata follows `SongRequest` validation. Invalid or duplicate input returns 400, an unknown release or artist returns 404, and a stale set or unavailable draft returns 409. |
| 21 | DELETE | `/admin/releases/{releaseId}/song-uploads/{uploadId}` | A | | 204 | Discards the caller's draft. Repeating the request is safe. |

### 1.3 Catalog and search

| # | Method | Path | Access | Body | Returns | Notes |
|---|---|---|---|---|---|---|
| 22 | GET | `/releases/{id}` | U | | `ReleaseResponse` | All tracks in track order. |
| 23 | GET | `/playlists/{id}` | U | | `PlaylistResponse` | All tracks in playlist order. Private playlists return 404 for other users. |
| 24 | GET | `/artists/{id}` | U | | `ArtistResponse` | All releases, newest first. |
| 25 | GET | `/songs/{id}/audio/{quality}` | U | | 302 | Quality is `low` (HE-AAC 64 kbps), `medium` (AAC-LC 128 kbps), `high` (AAC-LC 256 kbps) or `lossless` (FLAC). The signed redirect supports `Range` and updates Library Recent. Send both `sourceType` (`PLAYLIST` or `RELEASE`) and `sourceId` (UUID), or omit both. An incomplete pair returns 400. |
| 26 | GET | `/search` | U | | `SliceResponse<TypedItemResponse>` | Requires `q` of 1–100 characters. Mixed results rank by exact, prefix and substring matches, then by name, type and ID. |
| 27 | GET | `/search/songs` | U | | `SliceResponse<SongResponse>` | Requires `q` of 1–100 characters. |
| 28 | GET | `/search/releases` | U | | `SliceResponse<ReleaseSummaryResponse>` | Optional `q` up to 100 characters. Blank lists by title. |
| 29 | GET | `/search/playlists` | U | | `SliceResponse<PlaylistSummaryResponse>` | Requires `q` of 1–100 characters. Search hides other users' private playlists. |
| 30 | GET | `/search/artists` | U | | `SliceResponse<ArtistSummaryResponse>` | Optional `q` up to 100 characters. Blank lists by name. |
| 31 | GET | `/search/genres` | U | | `SliceResponse<GenreResponse>` | Optional `q` up to 100 characters. Filters by name substring. Sorts by name ignoring case, then ID. |

### 1.4 Library, playlists and comments

| # | Method | Path | Access | Body | Returns | Notes |
|---|---|---|---|---|---|---|
| 32 | POST | `/library/sync` | U | `SyncRequest` | 200 `SyncResponse` | Send each cached `updatedAt` or null for incomplete data or expired artwork. Use empty maps for initial sync. All twelve response lists are present. Items omitted from the delta are unchanged. Unavailable IDs take precedence over membership removals. |
| 33 | PUT | `/library/releases/{id}` | U | | 204 | Save a release. |
| 34 | DELETE | `/library/releases/{id}` | U | | 204 | Unsave a release. |
| 35 | PUT | `/library/playlists/{id}` | U | | 204 | Save a playlist. Inaccessible playlists return 404. |
| 36 | DELETE | `/library/playlists/{id}` | U | | 204 | Deletes the caller's own playlist or unsaves another user's playlist. |
| 37 | PUT | `/library/artists/{id}` | U | | 204 | Follow an artist. |
| 38 | DELETE | `/library/artists/{id}` | U | | 204 | Unfollow an artist. |
| 39 | PUT | `/library/songs/{id}` | U | | 204 | Favorite a song. |
| 40 | DELETE | `/library/songs/{id}` | U | | 204 | Remove a favorite. Downloads are retained. |
| 41 | POST | `/playlists` | U | multipart `PlaylistRequest` | 201 `PlaylistSummaryResponse` | Creates and saves atomically. Accepts an optional JPEG/PNG cover in `file`. A missing song returns 404 with its ID in `songIds`. Returns 409 at the limit of 200 owned playlists. |
| 42 | PUT | `/playlists/{id}` | U owner | multipart `PlaylistRequest` | 200 `PlaylistSummaryResponse` | Send the full ordered `songIds` and loaded `updatedAt`. A missing version returns 400 and a stale version returns 409. A missing song returns 404 with its ID in `songIds`. Omitting `file` keeps the cover. Making a playlist private removes other users' saved links. |
| 43 | PUT | `/playlists/{id}/songs/{songId}` | U owner | | 204 | Appends one song. A retry leaves order and Recent unchanged. Returns 409 if the 1000-song limit is reached. |
| 44 | GET | `/songs/{id}/comments` | U | | `SliceResponse<CommentResponse>` | Top-level comments, newest first. |
| 45 | GET | `/comments/{id}/replies` | U | | `SliceResponse<CommentResponse>` | Oldest first. |
| 46 | POST | `/songs/{id}/comments` | U | `CommentRequest` | 201 `CommentResponse` | |
| 47 | POST | `/comments/{id}/replies` | U | `CommentRequest` | 201 `CommentResponse` | A reply to another reply returns 400. |
| 48 | DELETE | `/comments/{id}` | U author / A | | 204 | Also deletes its replies. |

## 2. Objects

A `?` marks a nullable or optional field. JSON enum values use uppercase.

When creating or replacing a playlist, a 404 for missing songs returns a `ProblemDetail` with `detail: "Song not found."` and `songIds` containing every missing ID from the request. The playlist write is rolled back.

```text
RegisterRequest         { username, email, password }
LoginRequest            { usernameOrEmail, password }
RefreshTokenRequest     { refreshToken }
ProfileRequest          {}
PlaylistRequest         { title: string (1–255), isPrivate: boolean, songIds: UUID[] (up to 1000 unique IDs), updatedAt?: Instant }
CommentRequest          { content: string (up to 2000) }
ArtistRequest           { name: string (up to 255) }
GenreRequest            { name: string (up to 100) }
ReleaseRequest          { title: string (up to 255), releaseType, releaseDate: ISO local date, artistIds: UUID[] (1–20 unique IDs, ordered), genreIds?: UUID[] (up to 20 unique IDs) }
SongRequest             { title: string (up to 255), description: string? (up to 4000), artistIds: UUID[] (1–20 unique IDs, ordered) }

SyncRequest {
  releases: Map<UUID, Instant?>, playlists: Map<UUID, Instant?>, artists: Map<UUID, Instant?>,
  favoritedSongs: Map<UUID, Instant?>, downloadedSongs: Map<UUID, Instant?> (non-favorites selected for individual download or already downloaded, including through a collection)
}

AuthResponse            { accessToken, refreshToken, user: UserResponse }
UserResponse            { id, username, email, createdAt, role: USER|ADMIN, avatarUrl: string? }
UserSummaryResponse     { id, username, avatarUrl: string? }
SliceResponse<T>        { content: T[], hasNext: boolean }

ArtistSummaryResponse   { id, name, avatarUrl: string?, lastActivityAt: Instant?, updatedAt: Instant, followedAt: Instant? }
ArtistResponse          { ...ArtistSummaryResponse, releases: ReleaseSummaryResponse[] }
GenreResponse           { id, name, slug }

ReleaseSummaryResponse  { id, title, coverUrl: string?, releaseType: ALBUM|SINGLE|EP|COMPILATION, releaseDate, songCount, artists: ArtistSummaryResponse[], lastActivityAt: Instant?, updatedAt: Instant, savedAt: Instant? }
ReleaseResponse         { ...ReleaseSummaryResponse, songs: SongSummaryResponse[], genreIds: UUID[] }

SongSummaryResponse     { id, title, durationSeconds, trackNumber, artists: ArtistSummaryResponse[], lastActivityAt: Instant?, updatedAt: Instant, description: string?, favoritedAt: Instant? }
SongResponse            { ...SongSummaryResponse, releaseId, releaseTitle, coverUrl: string? }

PlaylistSummaryResponse { id, title, coverUrl: string?, isPrivate, owner: UserSummaryResponse, songCount, lastActivityAt: Instant?, updatedAt: Instant, savedAt: Instant? }
PlaylistResponse        { ...PlaylistSummaryResponse, songs: SongResponse[] }

CommentResponse         { id, content, commentedAt, user: UserSummaryResponse, replyCount }

TypedItemResponse       { type: "SONG", ...SongResponse } | { type: "RELEASE", ...ReleaseSummaryResponse } | { type: "PLAYLIST", ...PlaylistSummaryResponse } | { type: "ARTIST", ...ArtistSummaryResponse }
IdResponse              { id: UUID }

SyncResponse {
  releases: ReleaseResponse[], playlists: PlaylistResponse[], artists: ArtistResponse[], songs: SongResponse[],
  unsavedReleaseIds: UUID[], unsavedPlaylistIds: UUID[], unfollowedArtistIds: UUID[], unfavoritedSongIds: UUID[],
  unavailableReleaseIds: UUID[], unavailablePlaylistIds: UUID[], unavailableArtistIds: UUID[], unavailableSongIds: UUID[]
}
```
