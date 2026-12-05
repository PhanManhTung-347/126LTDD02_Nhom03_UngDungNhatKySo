using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed class Store(NhatKySoContext db, IHttpContextAccessor http)
{
    public NhatKySoContext Db { get; } = db;

    public DbSet<T> Table<T>() where T : class => Db.Set<T>();

    public async Task<T> Write<T>(Func<Task<T>> work, CancellationToken ct)
    {
        await using var transaction = await Db.Database.BeginTransactionAsync(ct);

        await Db.Database.ExecuteSqlRawAsync("""
            DECLARE @result int;
            EXEC @result = sys.sp_getapplock
                @Resource = N'NhatKySo.Mutations',
                @LockMode = 'Exclusive',
                @LockOwner = 'Transaction',
                @LockTimeout = 5000;
            IF @result < 0
                THROW 51001, 'Could not acquire NhatKySo write lock.', 1;
            """, ct);

        if (http.HttpContext?.User is { Identity.IsAuthenticated: true } principal)
        {
            var userId = Rule.User(principal);
            var sessionId = Rule.Session(principal);
            var role = principal.FindFirstValue("role");
            var now = DateTimeOffset.UtcNow;

            var active = await (
                from session in Table<DeviceSession>()
                join account in Table<Account>() on session.AccountId equals account.Id
                where session.Id == sessionId &&
                      account.Id == userId &&
                      !account.Locked &&
                      account.Verified &&
                      account.Role == role &&
                      session.RevokedAt == null &&
                      session.ExpiresAt > now
                select session.Id
            ).AnyAsync(ct);

            if (!active)
                throw new ApiError(401, "session_revoked",
                    "Phiên đăng nhập không còn hiệu lực.");
        }

        var result = await work();
        await Db.SaveChangesAsync(ct);
        await transaction.CommitAsync(ct);
        return result;
    }

    public async Task<Account> Account(Guid id, CancellationToken ct) =>
        await Table<Account>().SingleOrDefaultAsync(x => x.Id == id, ct)
        ?? throw Rule.Missing();

    public void Audit(Guid actor, string action, string target)
    {
        Table<AuditEvent>().Add(new AuditEvent
        {
            ActorId = actor,
            Action = action,
            Target = target,
            CreatedAt = DateTimeOffset.UtcNow
        });
    }
}
