# Nhajc use cases

- Nhajc is a music streaming app. For now, only Android.
- `#n` = endpoint number in [api.md](api.md).
- Bottom bar: Home, Search, Library, Admin (admins only).
- Top left: my avatar (#5), or the default Material 3 account icon if none → SettingsScreen.
- Multipart metadata uses a JSON `data` part. Staging audio (#19) sends only the FLAC in `file`. Omitting an image removes the account avatar (#6) or keeps the existing artist avatar (#8), release cover (#14) or playlist cover (#42).
- Search and comments take `page` and `size` and return `content` and `hasNext`. Load the next page with the same size. Release songs, playlist songs and artist releases are complete arrays.
- Images load from `avatarUrl` / `coverUrl`. Downloads keep cover artwork in offline app storage. A signed URL expires after 1 hour. Refresh its data for a new URL. Use the default icon when there is no cover or avatar.

## 1. Users

| Who | Can do |
|---|---|
| Guest | Register, log in |
| User | Every row in section 2, except Admin |
| Admin | Everything, plus delete any comment |

## 2. Cases

| Screen | Action | API | Rules |
|---|---|---|---|
| RegisterScreen | Register | #1 | Username and email must not be used yet (upper/lower case ignored) |
| LoginScreen | Log in | #2 | With username or email. Link to RegisterScreen |
| Whole app | Stay logged in | #3 | New access token every 15 min. After 30 days unused, log in again. A refresh token works once; using it again logs that device out |
| SettingsScreen | Account info | #5 | Shown when the screen opens, no button |
| | Change avatar | #6 | Tap the avatar. JPEG/PNG ≤ 5 MB |
| | Remove avatar | #6 | Back to the default icon |
| | Audio quality | | App setting only. Low (AAC 64k), Medium (128k), High (256k), Lossless (FLAC), or Auto (by Wi-Fi / mobile data). The player sends it in #25 |
| | Log out | #4 | Only this device |
| AdminScreen | Menu | | Create artist, Create genre, Create release. Each opens its own screen |
| CreateArtistScreen | Create artist | #7 | Multipart data: JSON {name}; file: optional avatar |
| CreateGenreScreen | Create genre | #10 | Name must be new |
| CreateReleaseScreen | Create release | #13 | 1–20 artists (the app shows them in this order everywhere), 0–20 genres (from #31, paged: read content, load next page while hasNext), optional cover in file; data contains JSON metadata with artistIds/genreIds arrays |
| Admin song uploads | Prepare FLAC | #19 | Upload one file per request. Review shows the audio duration. |
| | Review and publish | #20 | Edit draft titles, descriptions and credits. Drag old and new songs into their final order and save once. |
| | Discard a draft | #21 | Discard prepared audio before publishing. |
| ReleaseScreen | Open | #22 | Cover, type, date, artists and all songs in track order |
| | Save / unsave | #33, #34 | |
| PlaylistScreen | Open | #23 | Dedicated optional cover. Private: only the owner. Others get 404 |
| | Save / unsave | #35, #36 | Other users' public playlists only |
| | Edit mode | #42 | Owner only. Rename, change cover (once set, it can't be removed), make public/private, remove songs, drag to reorder. One Save sends everything, with the full song list in order and the loaded updatedAt. Making it private removes it from other users' libraries |
| | Save a copy | #41 | Make my own private playlist from an unavailable cached playlist. Preserve song order and download selection, and upload the cover if it was saved on the device. If the server reports missing song IDs, retry once with the remaining songs in the same order |
| | Delete | #36 | Owner only. Also the owner's "remove from library" |
| ArtistScreen | Open | #24 | Name, avatar, all releases (newest release date first). Followed artists can browse their cached discography offline |
| | Follow / unfollow | #37, #38 | |
| PlayerScreen | Play, seek | #25 | Fetch audio when it is unavailable on the device |
| | Record playback | #25 | A successful audio redirect records history and updates Recent for favorites, followed credits and the saved source. Offline playback updates local Recent |
| | Favorite / unfavorite | #39, #40 | Heart button |
| | Lock screen cover | | The song's release cover, already in the song list |
| | Comments (scroll down) | #44 | Newest first, 10 per page. Each shows avatar, username, reply count |
| | Replies | #45 | Oldest first |
| | Comment / reply | #46, #47 | Max 2000 characters. No reply to a reply |
| | Delete a comment | #48 | Author or admin. Its replies are deleted too |
| SearchScreen | Search all | #26 | Songs, releases, playlists, artists mixed. Best match first. Others' private playlists never show |
| | Search one type | #27, #28, #29, #30 | Select Songs, Releases, Playlists or Artists |
| LibraryScreen | Sync | #32 | At startup and on refresh, send Library IDs and downloaded songs with their updatedAt timestamps, including songs downloaded through a collection and songs selected for individual download. Store all saved playlists and releases with ordered tracks, credits, follows and favorites in Room. Offline browsing works before opening a collection or downloading audio |
| | Filter chips | | Releases, Playlists, Artists (followed), Songs (favorites). On the phone |
| | Search bar | | On the phone. Filters by title or name from the 3rd character |
| | Sort | | On the phone. Recent (default; latest save, play or playlist edit first), Name, Artist (playlists: owner; not for artists), Downloaded (only downloaded, newest first) |
| | Create playlist (+) | #41 | Max 200 per user. Added to my library. Starts empty (`songIds` = []) |
| SongMenu (⋮ on a song) | Favorite / unfavorite | #39, #40 | In every song list (release, playlist, search, Library Songs) |
| | Add to playlist | #43 | In every song list and PlayerScreen. Lists my playlists (from the phone), plus "New playlist" (#41). Goes to the end. Adding it twice does nothing. Max 1000 songs |
| HomeScreen | Saved releases, playlists, followed artists, favorites | #32 | Cached on phone; refresh syncs library |
| Admin artist | Browse, edit or delete | #30, #8, #9 | Open the list without a query and filter by name. Existing credits block deletion. |
| Admin release | Browse, edit or delete | #28, #14, #15 | Open the list without a query and filter by title. Deletion removes its songs and schedules media cleanup. |
| Admin song | Edit metadata or delete | #16, #17 | Edit title, description and credits for a published song. |
| | Reorder published songs | #18 | Drag tracks and save the full order. |
| Admin genre | Browse, rename or delete | #31, #11, #12 | Filter by name. Deletion unlinks the genre from releases. |
