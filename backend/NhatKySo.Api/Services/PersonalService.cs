using System.Security.Claims;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public static class PersonalService
{


    internal static async Task<IResult> Pull(long? cursor, int? limit, ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        var owner = Rule.User(user);
        var since = cursor ?? 0;
        if (since < 0 || since > (await s.Account(owner, ct)).SyncVersion) throw Rule.Bad("Cursor không hợp lệ.");
        var take = Rule.Take(limit, 200);
        var rows = await s.Table<PersonalItem>().AsNoTracking().Where(x => x.AccountId == owner && x.Version > since)
            .OrderBy(x => x.Version).Take(take + 1).ToListAsync(ct);
        var output = await Export(s, rows.Take(take).ToArray(), ct);
        return Results.Ok(new
        {
            items = output,
            nextCursor = output.LastOrDefault()?.Version ?? since,
            hasMore = rows.Count > take
        });
    }

    internal static async Task<IResult> ListItems(string? kind, int? limit, long? before, ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        var owner = Rule.User(user);
        var query = s.Table<PersonalItem>().AsNoTracking().Where(x => x.AccountId == owner && !x.IsDeleted);
        if (kind is not null)
        {
            var selectedKind = Rule.Choice(kind, "DIARY", "MOMENT", "ACTIVITY", "CATEGORY", "GPS", "PROFILE");
            query = query.Where(x => x.Kind == selectedKind);
        }
        if (before is <= 0) throw Rule.Bad("Mốc phân trang phải lớn hơn 0.");
        if (before is not null) query = query.Where(x => x.Version < before);
        var items = await Export(s, await query.OrderByDescending(x => x.Version).Take(Rule.Take(limit)).ToArrayAsync(ct), ct);
        return Results.Ok(new { items, nextBefore = items.LastOrDefault()?.Version });
    }
    internal static async Task<IResult> GetItem(Guid id, ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        var row = await s.Table<PersonalItem>().AsNoTracking().SingleOrDefaultAsync(x => x.Id == id
            && x.AccountId == Rule.User(user), ct) ?? throw Rule.Missing();
        return Results.Ok((await Export(s, [row], ct))[0]);
    }

    internal static async Task<IResult> Push(ChangeRequest change, ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        var userId = Rule.User(user);
        var kind = Rule.Choice(change.Kind, "DIARY", "MOMENT", "ACTIVITY", "CATEGORY", "GPS", "PROFILE");
        Rule.Id(change.Id);
        Rule.Id(change.OperationId);
        if (change.BaseVersion < 0) throw Rule.Bad("Phiên bản không hợp lệ.");
        if (change.Data.ValueKind == JsonValueKind.Undefined) throw Rule.Bad("Gửi trường data, dùng null khi xóa.");
        var hash = Rule.Hash(JsonSerializer.Serialize(change, Rule.Json));

        var result = await s.Write(async () =>
        {
            var account = await s.Account(userId, ct);
            if (account.Locked) throw Rule.Denied();
            var previous = await s.Table<SyncOperation>().SingleOrDefaultAsync(x =>
                x.AccountId == userId && x.Id == change.OperationId, ct);
            if (previous is not null)
            {
                if (previous.RequestHash != hash) throw Rule.Conflict("operationId đã dùng cho nội dung khác.");
                return new { id = previous.ItemId, version = previous.AppliedVersion };
            }

            var item = await s.Table<PersonalItem>().SingleOrDefaultAsync(x => x.Id == change.Id, ct);
            if (item is not null && item.AccountId != userId) throw Rule.Missing();
            if (item is not null && item.Kind != kind) throw Rule.Conflict("Không đổi loại bản ghi.");
            if ((item?.Version ?? 0) != change.BaseVersion)
            {
                var serverItem = item is null ? null : (await Export(s, [item], ct))[0];
                throw new ApiError(409, "stale_version", "Bản ghi đã thay đổi. Hãy chọn phiên bản cần giữ trước khi gửi lại.",
                    new()
                    {
                        ["serverVersion"] = item?.Version ?? 0,
                        ["itemId"] = change.Id,
                        ["serverItem"] = serverItem
                    });
            }

            var ids = change.MediaIds ?? [];
            if (ids.Length > 10 || ids.Distinct().Count() != ids.Length || ids.Contains(Guid.Empty))
                throw Rule.Bad("Danh sách ảnh không hợp lệ.");
            if (change.Delete && item is null) throw Rule.Missing();
            if (item is null && await s.Table<PersonalItem>().CountAsync(x => x.AccountId == userId, ct) >= 20_000)
                throw Rule.Conflict("Tài khoản đã đạt giới hạn bản ghi.");

            if (change.Delete && item is { Kind: "CATEGORY", IsDeleted: false } &&
                Rule.JsonText(Rule.Read(item.Payload), "systemKey", 30, false) == "other")
                throw Rule.Conflict("Danh mục Khác cần được giữ lại.");

            if (!change.Delete)
            {
                if (kind == "DIARY")
                {
                    var day = change.LocalDay ?? throw Rule.Bad("Nhật ký cần localDay dạng yyyy-MM-dd.");
                    // Giữ ngày lịch người dùng đã chọn, độc lập với múi giờ của máy chủ.
                    if (day < new DateOnly(1900, 1, 1) || day > DateOnly.FromDateTime(DateTime.UtcNow.AddDays(1)))
                        throw Rule.Bad("Ngày nhật ký không hợp lệ.");
                    var daily = await s.Table<PersonalItem>().AsNoTracking().SingleOrDefaultAsync(x =>
                        x.AccountId == userId && x.Kind == "DIARY" && !x.IsDeleted
                        && x.LocalDay == day && x.Id != change.Id, ct);
                    if (daily is not null)
                        throw new ApiError(409, "duplicate_day", "Ngày này đã có nhật ký. Hãy hợp nhất với bản ghi đã có.",
                            new()
                            {
                                ["itemId"] = daily.Id,
                                ["serverVersion"] = daily.Version,
                                ["serverItem"] = (await Export(s, [daily], ct))[0]
                            });
                }
                else if (change.LocalDay is not null) throw Rule.Bad("localDay chỉ dùng cho nhật ký.");

                if (ids.Length > 0 && await s.Table<MediaFile>().CountAsync(m =>
                    m.OwnerId == userId && ids.Contains(m.Id), ct) != ids.Length)
                    throw new ApiError(400, "missing_media",
                        "Ảnh chưa có trên máy chủ hoặc không thuộc tài khoản. Hãy tải lại ảnh rồi gửi lại bản ghi.");
            }

            var payload = change.Delete ? "{}" : await Validate(s, userId, change.Id, kind, change.Data, ids.Length, ct);
            if (item is null)
            {
                item = new PersonalItem { Id = change.Id, AccountId = userId, Kind = kind };
                s.Table<PersonalItem>().Add(item);
            }
            if (!change.Delete) item.LocalDay = change.LocalDay;
            item.IsDeleted = change.Delete;
            item.Payload = payload;
            item.Version = ++account.SyncVersion;
            item.UpdatedAt = DateTimeOffset.UtcNow;
            await s.Db.SaveChangesAsync(ct);
            await SetImages(s, item.Id, change.Delete ? [] : ids, ct);
            if (change.Delete || (kind == "DIARY" && IsDraft(item)))
                await s.Table<ShareGrant>().Where(g => g.ItemId == item.Id).ExecuteDeleteAsync(ct);
            s.Table<SyncOperation>().Add(new SyncOperation
            {
                AccountId = userId,
                Id = change.OperationId,
                RequestHash = hash,
                ItemId = item.Id,
                AppliedVersion = item.Version
            });
            return new { id = item.Id, version = item.Version };
        }, ct);
        return Results.Ok(result);
    }

    internal static bool IsDraft(PersonalItem item) =>
        Rule.Read(item.Payload).TryGetProperty("isDraft", out var x) && x.ValueKind == JsonValueKind.True;

    internal static async Task SetImages(Store s, Guid id, Guid[] mediaIds, CancellationToken ct)
    {
        await s.Table<ItemImage>().Where(p => p.ItemId == id).ExecuteDeleteAsync(ct);
        for (var i = 0; i < mediaIds.Length; i++)
            s.Table<ItemImage>().Add(new ItemImage { ItemId = id, MediaId = mediaIds[i], Position = i });
    }

    internal static async Task<ItemDto[]> Export(Store s, PersonalItem[] rows, CancellationToken ct)
    {
        var ids = rows.Select(r => r.Id).ToArray();
        var linked = new List<ItemImage>();
        foreach (var chunk in ids.Chunk(500))
            linked.AddRange(await s.Table<ItemImage>().AsNoTracking().Where(x => chunk.Contains(x.ItemId)).ToListAsync(ct));
        var byItem = linked.ToLookup(x => x.ItemId);
        return rows.Select(x => new ItemDto(x.Id, x.Kind, x.LocalDay, x.IsDeleted, x.Version, x.UpdatedAt,
            x.IsDeleted ? null : Rule.Read(x.Payload),
            byItem[x.Id].OrderBy(p => p.Position).Select(p => p.MediaId).ToArray())).ToArray();
    }

    private static bool Flag(JsonElement d, string key)
    {
        if (!d.TryGetProperty(key, out var x)) return false;
        return x.ValueKind switch
        {
            JsonValueKind.True => true,
            JsonValueKind.False => false,
            _ => throw Rule.Bad($"{key} phải là true hoặc false.")
        };
    }

    private static double? Number(JsonElement d, string key, double min, double max, bool required)
    {
        if (d.TryGetProperty(key, out var x) && x.ValueKind == JsonValueKind.Number &&
            x.TryGetDouble(out var n) && double.IsFinite(n) && n >= min && n <= max) return n;
        if (!required && x.ValueKind is JsonValueKind.Undefined or JsonValueKind.Null) return null;
        throw Rule.Bad($"{key} vượt miền giá trị.");
    }

    private static async Task CheckRef(Store s, Guid owner, Guid? id, string kind,
        Guid sourceId, string field, CancellationToken ct)
    {
        if (id is null) return;
        var target = await s.Table<PersonalItem>().AsNoTracking()
            .Where(x => x.Id == id && x.AccountId == owner && x.Kind == kind)
            .Select(x => new { x.IsDeleted }).SingleOrDefaultAsync(ct);
        if (target is null)
            throw Rule.Bad($"Thiếu bản ghi liên kết {kind}. Hãy đồng bộ dữ liệu gốc trước.");
        if (!target.IsDeleted) return;

        // Keep an existing historical link editable, but do not create a new link
        // to a deleted parent or restore a child beneath a deleted parent.
        var oldPayload = await s.Table<PersonalItem>().AsNoTracking()
            .Where(x => x.Id == sourceId && x.AccountId == owner && !x.IsDeleted)
            .Select(x => x.Payload).SingleOrDefaultAsync(ct);
        if (oldPayload is null || Rule.Ref(Rule.Read(oldPayload), field, false) != id)
            throw new ApiError(409, "deleted_reference",
                $"Bản ghi liên kết {kind} đã bị xóa. Hãy khôi phục hoặc chọn bản ghi khác.",
                new() { ["referenceId"] = id, ["referenceKind"] = kind, ["field"] = field });
    }

    private static async Task<string> Validate(Store s, Guid owner, Guid id, string kind,
        JsonElement d, int count, CancellationToken ct)
    {
        if (d.ValueKind != JsonValueKind.Object) throw Rule.Bad("data phải là đối tượng JSON.");
        if ((kind == "MOMENT" && count != 1) || (kind == "PROFILE" && count > 1)
            || (kind is not ("DIARY" or "MOMENT" or "PROFILE") && count > 0))
            throw Rule.Bad("Số ảnh chưa phù hợp với loại bản ghi.");
        string Text(string key, int max, bool needed = true, bool multi = false) =>
            Rule.JsonText(d, key, max, needed, multi);
        var payload = new Dictionary<string, object?>();
        switch (kind)
        {
            case "DIARY":
                payload["title"] = Text("title", 120);
                payload["content"] = Text("content", 20000, false, true);
                payload["mood"] = Mood(Text("mood", 20, false));
                payload["createdAt"] = Rule.Ms(d, "createdAt");
                payload["isDraft"] = Flag(d, "isDraft");
                break;
            case "MOMENT":
                var diary = Rule.Ref(d, "diaryId", true);
                var activity = Rule.Ref(d, "activityId", false);
                await CheckRef(s, owner, diary, "DIARY", id, "diaryId", ct);
                await CheckRef(s, owner, activity, "ACTIVITY", id, "activityId", ct);
                var lat = Number(d, "latitude", -90, 90, false);
                var lon = Number(d, "longitude", -180, 180, false);
                var acc = Number(d, "accuracyMeters", 0, 100000, false);
                if (lat.HasValue != lon.HasValue || (acc.HasValue && !lat.HasValue))
                    throw Rule.Bad("Vị trí cần đủ vĩ độ và kinh độ.");
                payload = new()
                {
                    ["diaryId"] = diary,
                    ["activityId"] = activity,
                    ["title"] = Text("title", 120),
                    ["note"] = Text("note", 2000, false, true),
                    ["createdAt"] = Rule.Ms(d, "createdAt"),
                    ["mood"] = Mood(Text("mood", 20, false)) ?? "Bình yên",
                    ["isFavorite"] = Flag(d, "isFavorite"),
                    ["place"] = Text("place", 200, false),
                    ["latitude"] = lat,
                    ["longitude"] = lon,
                    ["accuracyMeters"] = acc
                };
                break;
            case "ACTIVITY":
                var start = Rule.Ms(d, "startedAt");
                var end = Rule.Ms(d, "endedAt");
                if (end < start) throw Rule.Bad("Giờ kết thúc phải sau giờ bắt đầu.");
                var duration = Number(d, "durationMillis", 0, end - start + 2000d, true)!.Value;
                if (duration != Math.Truncate(duration)) throw Rule.Bad("Thời lượng phải là số nguyên milliseconds.");
                var ownerDiary = Rule.Ref(d, "diaryId", false);
                var category = Rule.Ref(d, "categoryId", false);
                await CheckRef(s, owner, ownerDiary, "DIARY", id, "diaryId", ct);
                await CheckRef(s, owner, category, "CATEGORY", id, "categoryId", ct);
                payload = new()
                {
                    ["title"] = Text("title", 120),
                    ["category"] = Text("category", 40),
                    ["note"] = Text("note", 2000, false, true),
                    ["startedAt"] = start,
                    ["endedAt"] = end,
                    ["durationMillis"] = (long)duration,
                    ["diaryId"] = ownerDiary,
                    ["categoryId"] = category,
                    ["gpsEnabled"] = Flag(d, "gpsEnabled")
                };
                break;
            case "CATEGORY":
                payload = new()
                {
                    ["name"] = Text("name", 40),
                    ["description"] = Text("description", 120, false, true),
                    ["iconKey"] = Text("iconKey", 20),
                    ["colorKey"] = Text("colorKey", 20),
                    ["systemKey"] = Text("systemKey", 30, false) is { Length: > 0 } systemKey ? systemKey : null
                };
                break;
            case "GPS":
                var activityRef = Rule.Ref(d, "activityId", true);
                await CheckRef(s, owner, activityRef, "ACTIVITY", id, "activityId", ct);
                payload = new()
                {
                    ["activityId"] = activityRef,
                    ["recordedAt"] = Rule.Ms(d, "recordedAt"),
                    ["latitude"] = Number(d, "latitude", -90, 90, true),
                    ["longitude"] = Number(d, "longitude", -180, 180, true),
                    ["accuracyMeters"] = Number(d, "accuracyMeters", 0, 100000, true)
                };
                break;
            case "PROFILE":
                if (id != owner) throw Rule.Bad("ID hồ sơ phải trùng ID tài khoản.");
                payload = new()
                {
                    ["fullName"] = Rule.PersonName(Text("fullName", 80)),
                    ["displayName"] = Text("displayName", 80),
                    ["bio"] = Text("bio", 200, false, true)
                };
                (await s.Account(owner, ct)).DisplayName = (string)payload["displayName"]!;
                break;
        }
        return JsonSerializer.Serialize(payload, Rule.Json);
    }

    private static string? Mood(string value) => value.Length == 0 ? null :
        Rule.Choice(value, "Vui vẻ", "Bình yên", "Hào hứng", "Mệt mỏi", "Buồn", "Lo lắng", "Vui", "Buồn bã");

    internal static async Task<IResult> Upload(IFormFile file, Guid? mediaId, ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        if (file.Length is <= 0 or > 5 * 1024 * 1024) throw Rule.Bad("Ảnh phải từ 1 byte đến 5 MB.");
        using var buffer = new MemoryStream((int)file.Length);
        await file.CopyToAsync(buffer, ct);
        var bytes = buffer.ToArray();
        var mime = ImageMime(bytes);
        var owner = Rule.User(user);
        var id = Rule.Id(mediaId ?? Guid.NewGuid());
        await s.Write(async () =>
        {
            var previous = await s.Table<MediaFile>().SingleOrDefaultAsync(x => x.Id == id, ct);
            if (previous is not null)
            {
                if (previous.OwnerId != owner) throw Rule.Missing();
                if (!previous.Bytes.AsSpan().SequenceEqual(bytes)) throw Rule.Conflict("ID ảnh đã dùng cho tệp khác.");
                previous.CreatedAt = DateTimeOffset.UtcNow;
                return true;
            }
            var policy = await s.Table<BackupPolicy>().AsNoTracking().SingleAsync(x => x.Id == 1, ct);
            var used = await s.Table<MediaFile>().Where(x => x.OwnerId == owner).SumAsync(x => (long)x.ByteCount, ct);
            var backups = await s.Table<BackupVersion>().Where(x => x.AccountId == owner)
                .SumAsync(x => (long)x.ByteCount, ct);
            var quota = policy.QuotaMb * 1024L * 1024;
            var warning = quota * policy.WarningPercent / 100;
            if (used + backups + bytes.Length > quota) throw Rule.Conflict("Đã hết dung lượng ảnh.");
            if (used + backups < warning && used + backups + bytes.Length >= warning)
                s.Table<Notification>().Add(new Notification
                {
                    AccountId = owner,
                    ActorId = owner,
                    Kind = "QUOTA",
                    CreatedAt = DateTimeOffset.UtcNow
                });
            s.Table<MediaFile>().Add(new MediaFile
            {
                Id = id,
                OwnerId = owner,
                Bytes = bytes,
                ContentType = mime,
                ByteCount = bytes.Length,
                CreatedAt = DateTimeOffset.UtcNow
            });
            return true;
        }, ct);
        return Results.Ok(new { mediaId = id, contentType = mime, byteCount = bytes.Length });
    }

    private static string ImageMime(ReadOnlySpan<byte> bytes)
    {
        if (bytes.StartsWith(new byte[] { 137, 80, 78, 71, 13, 10, 26, 10 })) return "image/png";
        if (bytes.StartsWith(new byte[] { 255, 216, 255 })) return "image/jpeg";
        if (bytes.Length >= 12 && bytes[..4].SequenceEqual("RIFF"u8) && bytes[8..12].SequenceEqual("WEBP"u8))
            return "image/webp";
        throw Rule.Bad("Chỉ hỗ trợ JPG, PNG hoặc WebP.");
    }

    internal static async Task<IResult> Download(Guid id, ClaimsPrincipal user, Store s, HttpContext http, CancellationToken ct)
    {
        var owner = Rule.User(user);
        var visible = SharingService.VisibleIds(s, owner);
        var file = await s.Table<MediaFile>().AsNoTracking().SingleOrDefaultAsync(x => x.Id == id &&
            (x.OwnerId == owner || s.Table<ItemImage>().Any(p => p.MediaId == id && visible.Contains(p.ItemId))), ct)
            ?? throw Rule.Missing();
        http.Response.Headers.CacheControl = "private, no-store";
        http.Response.Headers.XContentTypeOptions = "nosniff";
        return Results.File(file.Bytes, file.ContentType);
    }
}
