# Music Map backend

## Migration và schema

V15 đã được áp dụng nên giữ nguyên checksum. V16__normalize_music_map.sql chuyển dữ liệu sang schema chuẩn hóa, không reset database.

| Bảng | Nội dung |
|---|---|
| music_map_regions | Catalog vùng và phạm vi toàn quốc VN |
| music_map_consent_periods | Chủ tài khoản cố định của mỗi đợt đồng ý |
| music_map_consents | Trạng thái và đợt đồng ý hiện tại; FK kép giữ đúng chủ |
| music_map_region_confirmations | Đợt đồng ý, mã tỉnh/thành, thời điểm xác nhận và hết hạn |
| music_map_listening_events | ID, song_id, confirmation_id, started_at, received_at |
| music_map_artist_regions | Nghệ sĩ địa phương, ORIGIN/BASE và căn cứ |
| music_map_playlist_regions | Playlist tuyển chọn và thứ tự theo vùng |
| music_map_snapshots | Mốc thống kê và hiệu lực công bố |
| music_map_rankings | Một dòng theo snapshot, vùng và kỳ 7/30 ngày |
| music_map_ranking_songs | Một bài/thứ hạng, có FK tới ranking và songs |

```mermaid
erDiagram
    users ||--o{ music_map_consent_periods : owns
    users ||--o| music_map_consents : configures
    music_map_consent_periods ||--o| music_map_consents : current
    music_map_consent_periods ||--o{ music_map_region_confirmations : authorizes
    music_map_regions ||--o{ music_map_region_confirmations : locates
    music_map_region_confirmations ||--o{ music_map_listening_events : validates
    songs ||--o{ music_map_listening_events : played
    music_map_snapshots ||--o{ music_map_rankings : publishes
    music_map_regions ||--o{ music_map_rankings : scopes
    music_map_rankings ||--o{ music_map_ranking_songs : orders
    songs ||--o{ music_map_ranking_songs : ranked
```

Event không sao chép user/epoch/region: truy qua confirmation → consent_period. Ranking là projection có thể tính lại, tách biệt dữ liệu gốc; không lưu danh sách ID dạng CSV. Khi migration phát hiện event cũ khác chủ/epoch/vùng của confirmation, migration dừng để sửa dữ liệu thay vì âm thầm thay đổi lịch sử.

## Quy tắc lượt nghe

Android dùng callback Media3 thực sự bắt đầu phát của Library. Không còn ngưỡng 30 giây/50% bài; pause/resume và buffering không tạo lượt mới. Cấp URL audio không được tính là đã phát.

POST /api/v1/music-map/listening-events nhận JSON {"events":[{"id":"UUID","songId":"UUID","confirmationId":"UUID","epoch":"UUID","startedAt":"ISO-8601 UTC"}]}.
Các chuỗi UUID là placeholder cần thay bằng UUID hợp lệ. Client cũ có elapsedMs vẫn được chấp nhận; trường này bị bỏ qua. Response và đường dẫn API hiện có giữ nguyên.

BE lấy tài khoản từ xác thực, kiểm tra đồng ý/đợt đồng ý và confirmation đúng chủ. Xác nhận vùng có hạn 24 giờ; nhận sự kiện offline trong 72 giờ và lệch đồng hồ tương lai tối đa 5 phút. ID chống trùng ở database; rút đồng ý xóa confirmation/event và vô hiệu hóa snapshot. Bật lại tạo đợt mới, không phục hồi hàng đợi cũ.

Thống kê chạy mỗi 15 phút, kỳ 7/30 ngày, tối đa 3 lượt/người/bài/ngày Asia/Ho_Chi_Minh xuyên vùng. Xếp hạng ưu tiên người nghe duy nhất, lượt được tính, thời điểm gần nhất, UUID. Mỗi bài cần 5 người nghe khác nhau. Snapshot lưu 2 ngày, event tối đa 90 ngày.

API khám phá cần đăng nhập; API /admin/music-map cần ADMIN. Danh sách endpoint và hướng dẫn sử dụng được cập nhật trong docs/music-map.md của repository Android.
