using System.Security.Claims;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public static class MediaService
{
    // Unlinked uploads may still belong to an unfinished/offline sync operation.
    public const int GraceDays = 7;
    public const int BatchSize = 200;



    internal static async Task<IResult> Usage(ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        var owner = Rule.User(user);
        var policy = await s.Table<BackupPolicy>().AsNoTracking().SingleAsync(x => x.Id == 1, ct);
        var mediaBytes = await s.Table<MediaFile>().Where(x => x.OwnerId == owner)
            .SumAsync(x => (long)x.ByteCount, ct);
        var backupBytes = await s.Table<BackupVersion>().Where(x => x.AccountId == owner)
            .SumAsync(x => (long)x.ByteCount, ct);
        var quotaBytes = policy.QuotaMb * 1024L * 1024;
        return Results.Ok(new
        {
            mediaBytes,
            backupBytes,
            usedBytes = mediaBytes + backupBytes,
            quotaBytes,
            availableBytes = Math.Max(0, quotaBytes - mediaBytes - backupBytes),
            policy.WarningPercent,
            cleanupGraceDays = GraceDays
        });
    }

    internal static async Task<IResult> Cleanup(
        CleanupMediaRequest request, ClaimsPrincipal user, Store s, CancellationToken ct)
    {
        var owner = Rule.User(user);
        var result = await s.Write(async () =>
        {
            // Use the existing mutation lock: a concurrent push or backup cannot add
            // a reference between this check and the deletion.
            var protectedIds = new HashSet<Guid>();
            var backups = s.Table<BackupVersion>().AsNoTracking()
                .Where(x => x.AccountId == owner && x.Status == "READY")
                .Select(x => x.Snapshot);
            await foreach (var json in backups.AsAsyncEnumerable().WithCancellation(ct))
            {
                // Fail closed if any READY backup cannot be read.
                foreach (var item in BackupSnapshot.Read(json, owner))
                    protectedIds.UnionWith(item.MediaIds);
            }

            var cutoff = DateTimeOffset.UtcNow.AddDays(-GraceDays);
            var candidates = s.Table<MediaFile>().AsNoTracking()
                .Where(m => m.OwnerId == owner && m.CreatedAt < cutoff
                    && !s.Table<ItemImage>().Any(link => link.MediaId == m.Id))
                .OrderBy(m => m.CreatedAt).ThenBy(m => m.Id)
                .Select(m => new { m.Id, m.ByteCount });

            var ids = new List<Guid>();
            long bytes = 0;
            var hasMore = false;
            // Stream metadata only; image bytes never enter the cleanup process.
            await foreach (var candidate in candidates.AsAsyncEnumerable().WithCancellation(ct))
            {
                if (protectedIds.Contains(candidate.Id)) continue;
                if (ids.Count == BatchSize) { hasMore = true; break; }
                ids.Add(candidate.Id);
                bytes += candidate.ByteCount;
            }

            var deleted = 0;
            if (!request.DryRun && ids.Count > 0)
            {
                deleted = await s.Table<MediaFile>()
                    .Where(m => m.OwnerId == owner && ids.Contains(m.Id)
                        && !s.Table<ItemImage>().Any(link => link.MediaId == m.Id))
                    .ExecuteDeleteAsync(ct);
                if (deleted != ids.Count)
                    throw Rule.Conflict("Liên kết ảnh đã thay đổi. Hãy kiểm tra lại dung lượng.");
                s.Audit(owner, "MEDIA_CLEANUP", $"{owner:D} files={deleted} bytes={bytes}");
            }

            return new
            {
                request.DryRun,
                eligibleFiles = ids.Count,
                eligibleBytes = bytes,
                deletedFiles = deleted,
                freedBytes = request.DryRun ? 0L : bytes,
                graceDays = GraceDays,
                batchSize = BatchSize,
                hasMore
            };
        }, ct);
        return Results.Ok(result);
    }
}
