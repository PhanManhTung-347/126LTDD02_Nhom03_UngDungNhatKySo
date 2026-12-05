using System.Security.Claims;
using System.Text;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public static class AdminService
{
    private const int SnapshotLimit = 10 * 1024 * 1024;


    private static IQueryable<object> BackupCards(Store s, IQueryable<BackupVersion> rows) =>
        from b in rows
        join u in s.Table<Account>() on b.AccountId equals u.Id
        select new { b.Id, b.AccountId, u.Email, b.Status, b.ByteCount, b.Error, b.CreatedAt };

    internal static async Task<IResult> BackupList(Guid? accountId, string? status, int? offset, int? limit, Store s, CancellationToken ct)
    {
        var q = s.Table<BackupVersion>().AsNoTracking().AsQueryable();
        if (accountId is not null) q = q.Where(x => x.AccountId == accountId);
        if (status is not null)
        {
            var state = Rule.Choice(status, "READY", "FAILED");
            q = q.Where(x => x.Status == state);
        }
        return Results.Ok(await BackupCards(s, q.OrderByDescending(x => x.CreatedAt).ThenBy(x => x.Id)
            .Skip(Offset(offset)).Take(Rule.Take(limit))).ToListAsync(ct));
    }

    private static int Offset(int? n) => Math.Clamp(n ?? 0, 0, 100_000);

    internal static async Task<IResult> BackupDetail(
    Guid id, Store s, CancellationToken ct)
    {
        var row = await (
            from backup in s.Table<BackupVersion>().AsNoTracking()
            join account in s.Table<Account>().AsNoTracking()
                on backup.AccountId equals account.Id
            where backup.Id == id
            select new
            {
                backup.Id,
                backup.AccountId,
                account.Email,
                backup.Status,
                backup.ByteCount,
                backup.Error,
                backup.CreatedAt
            }
        ).SingleOrDefaultAsync(ct) ?? throw Rule.Missing();

        var isLatestReady = row.Status == "READY"
            && row.Id == await LatestReadyBackup(s, row.AccountId, ct);

        return Results.Ok(new
        {
            row.Id,
            row.AccountId,
            row.Email,
            row.Status,
            row.ByteCount,
            row.Error,
            row.CreatedAt,
            isLatestReady
        });
    }

    internal static async Task<IResult> MyBackups(ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var owner = await s.Account(Rule.User(u), ct);
        var rows = await s.Table<BackupVersion>().AsNoTracking().Where(x => x.AccountId == owner.Id)
            .OrderByDescending(x => x.CreatedAt).ThenBy(x => x.Id).Take(60)
            .Select(x => new { x.Id, x.Status, x.ByteCount, x.Error, x.CreatedAt }).ToListAsync(ct);
        return Results.Ok(new { syncVersion = owner.SyncVersion, items = rows });
    }

    private static IResult BackupReply(BackupVersion row) => row.Status == "READY"
        ? Results.Ok(new { row.Id, row.Status, row.ByteCount, row.CreatedAt })
        : Results.Problem(statusCode: 409, title: "backup_failed", detail: row.Error,
            extensions: new Dictionary<string, object?> { ["backupId"] = row.Id });

    private static async Task<BackupVersion> CreateBackup(Store s, Guid owner, Guid actor, bool admin, CancellationToken ct)
    {
        return await s.Write(async () =>
        {
            var user = await s.Account(owner, ct);
            if (user.Role != "USER") throw Rule.Bad("Chỉ sao lưu tài khoản người dùng.");
            var policy = await s.Table<BackupPolicy>().SingleAsync(x => x.Id == 1, ct);
            var query = s.Table<PersonalItem>().AsNoTracking().Where(x => x.AccountId == owner && !x.IsDeleted);
            var totalChars = await query.SumAsync(x => (long)x.Payload.Length, ct);
            var data = totalChars <= SnapshotLimit
                ? JsonSerializer.Serialize(await PersonalService.Export(s,
                    await query.OrderBy(x => x.Version).ToArrayAsync(ct), ct), Rule.Json)
                : null;
            var bytes = data is null ? SnapshotLimit + 1 : Encoding.UTF8.GetByteCount(data);
            var moment = DateTimeOffset.UtcNow;
            var minTime = moment.AddDays(-policy.RetentionDays);
            var latest = await LatestReadyBackup(s, owner, ct);
            await s.Table<BackupVersion>().Where(x => x.AccountId == owner && x.CreatedAt < minTime
                && x.Id != latest).ExecuteDeleteAsync(ct);
            var history = await s.Table<BackupVersion>().Where(x => x.AccountId == owner)
                .Select(x => new { x.Id, x.Status, x.ByteCount, x.CreatedAt }).OrderByDescending(x => x.CreatedAt)
                .ThenByDescending(x => x.Id).ToListAsync(ct);
            var preserved = history.Where(x => x.Status == "READY").Take(policy.MaxVersions - 1).ToArray();
            var media = await s.Table<MediaFile>().Where(x => x.OwnerId == owner).SumAsync(x => (long)x.ByteCount, ct);
            var ok = bytes <= SnapshotLimit && media + bytes + preserved.Sum(x => (long)x.ByteCount) <= policy.QuotaMb * 1024L * 1024;
            var row = new BackupVersion
            {
                Id = Guid.NewGuid(),
                AccountId = owner,
                CreatedAt = moment,
                Status = ok ? "READY" : "FAILED",
                ByteCount = ok ? bytes : 0,
                Snapshot = ok ? data : null,
                Error = ok ? null : "Vượt dung lượng cho phép hoặc ảnh chụp dữ liệu lớn hơn 10 MB."
            };
            var overflow = history.Where(x => x.Status == row.Status).Skip(policy.MaxVersions - 1).Select(x => x.Id).ToArray();
            if (overflow.Length > 0)
                await s.Table<BackupVersion>().Where(x => overflow.Contains(x.Id)).ExecuteDeleteAsync(ct);
            s.Table<BackupVersion>().Add(row);
            var before = media + preserved.Sum(x => (long)x.ByteCount);
            var warning = policy.QuotaMb * 1024L * 1024 * policy.WarningPercent / 100;
            if (ok && before < warning && before + bytes >= warning)
                s.Table<Notification>().Add(new Notification
                {
                    AccountId = owner,
                    ActorId = owner,
                    Kind = "QUOTA",
                    CreatedAt = moment
                });
            if (admin)
            {
                s.Audit(actor, "BACKUP_RETRY", owner.ToString("D"));
                s.Table<Notification>().Add(new Notification
                {
                    AccountId = owner,
                    ActorId = actor,
                    Kind = "BACKUP",
                    RelatedId = row.Id,
                    CreatedAt = moment
                });
            }
            return row;
        }, ct);
    }

    internal static async Task<IResult> Restore(Guid id, RestoreRequest request, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var owner = Rule.User(u);
        var result = await s.Write(async () =>
        {
            var user = await s.Account(owner, ct);
            if (user.SyncVersion != request.ExpectedSyncVersion)
                throw Rule.Conflict("Dữ liệu đã thay đổi. Hãy đồng bộ rồi xác nhận lại.");
            var copy = await s.Table<BackupVersion>().AsNoTracking().SingleOrDefaultAsync(x =>
                x.Id == id && x.AccountId == owner && x.Status == "READY", ct) ?? throw Rule.Missing();
            var snapshot = BackupSnapshot.Read(copy.Snapshot, owner).ToDictionary(x => x.Id);
            // Verify all media before changing contents. A broken backup must not
            // partially replace the user's live data.
            var mediaIds = snapshot.Values.SelectMany(x => x.MediaIds).Distinct().ToArray();
            foreach (var chunk in mediaIds.Chunk(500))
            {
                if (await s.Table<MediaFile>().CountAsync(x => x.OwnerId == owner && chunk.Contains(x.Id), ct)
                    != chunk.Length)
                    throw new ApiError(409, "backup_media_missing",
                        "Bản sao lưu thiếu ảnh trên máy chủ. Dữ liệu hiện tại được giữ nguyên.");
            }
            var rows = await s.Table<PersonalItem>().Where(x => x.AccountId == owner).ToListAsync(ct);
            if (snapshot.Keys.Except(rows.Select(x => x.Id)).Any()) throw Rule.Conflict("Bản sao lưu thiếu bản ghi gốc.");
            var existing = rows.Where(x => !x.IsDeleted || snapshot.ContainsKey(x.Id)).ToArray();
            // Release the one-diary-per-day index before restoring another diary for the same day.
            await s.Table<PersonalItem>().Where(x => x.AccountId == owner && !x.IsDeleted)
                .ExecuteUpdateAsync(update => update.SetProperty(x => x.IsDeleted, true), ct);
            var now = DateTimeOffset.UtcNow;
            foreach (var row in existing)
            {
                var found = snapshot.GetValueOrDefault(row.Id);
                row.IsDeleted = found is null;
                s.Db.Entry(row).Property(x => x.IsDeleted).IsModified = true;
                row.Payload = found?.Data?.GetRawText() ?? "{}";
                if (found is not null) row.LocalDay = found.LocalDay;
                row.UpdatedAt = now;
                row.Version = ++user.SyncVersion;
            }
            // Restore private contents without reviving older group access or collaboration.
            var affected = s.Table<PersonalItem>().Where(x => x.AccountId == owner).Select(x => x.Id);
            await s.Table<ShareGrant>().Where(g => affected.Contains(g.ItemId)).ExecuteDeleteAsync(ct);
            await s.Table<Reaction>().Where(x => affected.Contains(x.ItemId)).ExecuteDeleteAsync(ct);
            await s.Table<ShareMessage>().Where(x => affected.Contains(x.ItemId)).ExecuteDeleteAsync(ct);
            await s.Table<Notification>().Where(x => x.ItemId != null && affected.Contains(x.ItemId.Value)).ExecuteDeleteAsync(ct);
            await s.Table<ItemImage>().Where(x => affected.Contains(x.ItemId)).ExecuteDeleteAsync(ct);
            foreach (var (key, dto) in snapshot)
                s.Table<ItemImage>().AddRange(dto.MediaIds.Select((media, pos) => new ItemImage
                { ItemId = key, MediaId = media, Position = pos }));
            var profile = snapshot.Values.SingleOrDefault(x => x.Kind == "PROFILE");
            if (profile?.Data is { } pd) user.DisplayName = Rule.JsonText(pd, "displayName", 80);
            s.Audit(owner, "BACKUP_RESTORE", id.ToString("D"));
            return new { restored = snapshot.Count, syncVersion = user.SyncVersion };
        }, ct);
        return Results.Ok(result);
    }

    internal static async Task<IResult> Retry(Guid id, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var row = await s.Table<BackupVersion>().AsNoTracking().Where(x => x.Id == id && x.Status == "FAILED")
            .Select(x => new { x.AccountId }).SingleOrDefaultAsync(ct) ?? throw Rule.Missing();
        return BackupReply(await CreateBackup(s, row.AccountId, Rule.User(u), true, ct));
    }

    internal static async Task<IResult> DeleteBackup(Guid id, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        await s.Write(async () =>
        {
            var row = await s.Table<BackupVersion>().SingleOrDefaultAsync(x => x.Id == id, ct) ?? throw Rule.Missing();
            if (row.Id == await LatestReadyBackup(s, row.AccountId, ct))
                throw Rule.Conflict("Bản sao lưu hợp lệ mới nhất cần được giữ.");
            s.Table<BackupVersion>().Remove(row);
            s.Audit(Rule.User(u), "BACKUP_DELETE", id.ToString("D"));
            return true;
        }, ct);
        return Results.NoContent();
    }

    private static Task<Guid?> LatestReadyBackup(Store s, Guid id, CancellationToken ct) =>
        s.Table<BackupVersion>().Where(x => x.AccountId == id && x.Status == "READY")
            .OrderByDescending(x => x.CreatedAt).ThenByDescending(x => x.Id)
            .Select(x => (Guid?)x.Id).FirstOrDefaultAsync(ct);

    internal static async Task<IResult> Policy(PolicyRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        if (r.QuotaMb is < 10 or > 500 || r.MaxVersions is < 2 or > 10 || r.RetentionDays is < 7 or > 365
            || r.WarningPercent is < 50 or > 95)
            throw Rule.Bad("Dung lượng 10–500 MB, phiên bản 2–10, lưu 7–365 ngày, cảnh báo 50–95%.");
        var row = await s.Write(async () =>
        {
            var current = await s.Table<BackupPolicy>().SingleAsync(x => x.Id == 1, ct);
            current.QuotaMb = r.QuotaMb;
            current.MaxVersions = r.MaxVersions;
            current.RetentionDays = r.RetentionDays;
            current.WarningPercent = r.WarningPercent;
            s.Audit(Rule.User(u), "BACKUP_POLICY_UPDATE", "policy:1");
            return current;
        }, ct);
        return Results.Ok(row);
    }

    internal static async Task<IResult> Overview(Store s, CancellationToken ct)
    {
        var users = s.Table<Account>().Where(x => x.Role == "USER");
        var now = DateTimeOffset.UtcNow;
        var today = new DateTimeOffset(now.UtcDateTime.Date, TimeSpan.Zero);
        return Results.Ok(new
        {
            users = await users.CountAsync(ct),
            locked = await users.CountAsync(u => u.Locked, ct),
            devices = await s.Table<DeviceSession>().CountAsync(x => x.RevokedAt == null && x.ExpiresAt > now, ct),
            readyToday = await s.Table<BackupVersion>().CountAsync(x => x.Status == "READY" && x.CreatedAt >= today, ct),
            failedToday = await s.Table<BackupVersion>().CountAsync(x => x.Status == "FAILED" && x.CreatedAt >= today, ct),
            mediaBytes = await s.Table<MediaFile>().SumAsync(x => (long)x.ByteCount, ct)
        });
    }

    internal static async Task<IResult> Statistics(int? days, Store s, CancellationToken ct)
    {
        var span = days ?? 7;
        if (span is not (7 or 30)) throw Rule.Bad("Chọn 7 hoặc 30 ngày.");
        var first = new DateTimeOffset(DateTime.UtcNow.Date.AddDays(1 - span), TimeSpan.Zero);
        var last = first.AddDays(span);
        var sessions = await s.Table<DeviceSession>().Where(x => x.SeenAt >= first && x.SeenAt < last)
            .Select(x => new { x.AccountId, x.SeenAt }).ToListAsync(ct);
        var copies = await s.Table<BackupVersion>().Where(x => x.CreatedAt >= first && x.CreatedAt < last)
            .Select(x => new { x.Status, x.CreatedAt }).ToListAsync(ct);
        return Results.Ok(Enumerable.Range(0, span).Select(i =>
        {
            var day = first.AddDays(i).UtcDateTime.Date;
            return new
            {
                day = DateOnly.FromDateTime(day),
                usersLastSeen = sessions.Where(x => x.SeenAt.UtcDateTime.Date == day).Select(x => x.AccountId).Distinct().Count(),
                backupsReady = copies.Count(x => x.CreatedAt.UtcDateTime.Date == day && x.Status == "READY"),
                backupsFailed = copies.Count(x => x.CreatedAt.UtcDateTime.Date == day && x.Status == "FAILED")
            };
        }));
    }

    internal static async Task<IResult> AccountsList(string? query, bool? locked, int? offset, int? limit, Store s, CancellationToken ct)
    {
        var keyword = Rule.Text(query, "Từ khóa", 120, false);
        var accounts = s.Table<Account>().AsNoTracking().Where(x => x.Role == "USER");
        if (locked is not null) accounts = accounts.Where(x => x.Locked == locked.Value);
        if (keyword.Length > 0) accounts = accounts.Where(x => x.DisplayName.Contains(keyword) || x.Email.Contains(keyword));
        return Results.Ok(await accounts.OrderByDescending(x => x.CreatedAt).ThenBy(x => x.Id)
            .Skip(Offset(offset)).Take(Rule.Take(limit))
            .Select(x => new { x.Id, x.Email, x.DisplayName, x.Locked, x.Verified, x.CreatedAt }).ToListAsync(ct));
    }

    internal static async Task<IResult> AccountDetail(Guid id, Store s, CancellationToken ct)
    {
        var a = await s.Account(id, ct);
        if (a.Role != "USER") throw Rule.Missing();
        return Results.Ok(new
        {
            a.Id,
            a.Email,
            a.DisplayName,
            a.Locked,
            a.Verified,
            a.CreatedAt,
            mediaBytes = await s.Table<MediaFile>().Where(x => x.OwnerId == id).SumAsync(x => (long)x.ByteCount, ct),
            devices = await Devices(s, id, ct)
        });
    }

    internal static async Task<IResult> Lock(Guid id, LockRequest r, ClaimsPrincipal u, Store s, Accounts a, CancellationToken ct)
    {
        var reason = Rule.Text(r.Reason, "Lý do", 100);
        if (reason.Length < 5) throw Rule.Bad("Lý do cần từ 5 ký tự.");
        await s.Write(async () =>
        {
            var hit = await s.Account(id, ct);
            if (hit.Role != "USER") throw Rule.Denied();
            if (hit.Locked == r.Locked) return true;
            hit.Locked = r.Locked;
            if (r.Locked) await a.RevokeAll(id, ct);
            s.Audit(Rule.User(u), r.Locked ? "ACCOUNT_LOCK" : "ACCOUNT_UNLOCK", $"{id:D} {reason}");
            return true;
        }, ct);
        return Results.NoContent();
    }

    private static async Task<object> Devices(Store s, Guid id, CancellationToken ct) =>
        await s.Table<DeviceSession>().AsNoTracking().Where(x => x.AccountId == id)
            .OrderByDescending(x => x.SeenAt).Take(100)
            .Select(x => new { x.Id, x.DeviceName, x.CreatedAt, x.SeenAt, x.ExpiresAt, x.RevokedAt }).ToListAsync(ct);

    private static Task<bool> Revoke(Store s, Guid id, Guid actor, Guid session, CancellationToken ct) =>
        s.Write(async () =>
        {
            if (actor != id && (await s.Account(id, ct)).Role != "USER") throw Rule.Missing();
            var device = await s.Table<DeviceSession>().SingleOrDefaultAsync(x => x.Id == session && x.AccountId == id, ct)
                ?? throw Rule.Missing();
            if (device.RevokedAt is null)
            {
                device.RevokedAt = DateTimeOffset.UtcNow;
                s.Audit(actor, "DEVICE_REVOKE", session.ToString("D"));
            }
            return true;
        }, ct);

    internal static async Task<IResult> Audit(
    string? q, long? before, int? limit, Store s, CancellationToken ct)
    {
        var search = q?.Trim();
        if (search is { Length: > 150 })
            throw Rule.Bad("Từ khóa tìm kiếm tối đa 150 ký tự.");

        var events = s.Table<AuditEvent>().AsNoTracking()
            .Where(x => before == null || x.Id < before);

        if (!string.IsNullOrEmpty(search))
        {
            events = events.Where(x =>
                x.Action.Contains(search) || x.Target.Contains(search));
        }

        var rows = await events
            .OrderByDescending(x => x.Id)
            .Take(Rule.Take(limit))
            .Select(x => new { x.Id, x.ActorId, x.Action, x.Target, x.CreatedAt })
            .ToListAsync(ct);

        return Results.Ok(rows);
    }

    internal static async Task<IResult> AuditDetail(
        long id, Store s, CancellationToken ct)
    {
        var row = await s.Table<AuditEvent>().AsNoTracking()
            .Where(x => x.Id == id)
            .Select(x => new { x.Id, x.ActorId, x.Action, x.Target, x.CreatedAt })
            .SingleOrDefaultAsync(ct) ?? throw Rule.Missing();

        return Results.Ok(row);
    }
    internal static async Task<IResult> CreateMyBackup(ClaimsPrincipal u, Store s, CancellationToken ct)
        => BackupReply(await CreateBackup(s, Rule.User(u), Rule.User(u), false, ct));
    internal static async Task<IResult> GetDevices(ClaimsPrincipal u, Store s, CancellationToken ct)
        => Results.Ok(await Devices(s, Rule.User(u), ct));
    internal static async Task<IResult> RevokeMyDevice(Guid session, ClaimsPrincipal u, Store s, CancellationToken ct)
        {
            await Revoke(s, Rule.User(u), Rule.User(u), session, ct);
            return Results.NoContent();
        }
    internal static async Task<IResult> ListAccountDevices(Guid id, Store s, CancellationToken ct)
        {
            if ((await s.Account(id, ct)).Role != "USER") throw Rule.Missing();
            return Results.Ok(await Devices(s, id, ct));
        }
    internal static async Task<IResult> RevokeAccountDevice(Guid id, Guid session, ClaimsPrincipal u, Store s, CancellationToken ct)
        {
                await Revoke(s, id, Rule.User(u), session, ct);
                return Results.NoContent();
            }
    internal static async Task<IResult> GetBackupPolicy(Store s, CancellationToken ct)
        => Results.Ok(await s.Table<BackupPolicy>().AsNoTracking().SingleAsync(x => x.Id == 1, ct));
}
