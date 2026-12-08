using System.Globalization;
using System.IdentityModel.Tokens.Jwt;
using System.Net;
using System.Net.Mail;
using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using Google.Apis.Auth;
using Microsoft.AspNetCore.Identity;
using Microsoft.EntityFrameworkCore;
using Microsoft.IdentityModel.Tokens;

namespace NhatKySo.Api;

public sealed class Accounts(
    Store store, AuthOptions options, IPasswordHasher<Account> hasher, IConfiguration cfg)
{
    private static readonly string DummyHash = new PasswordHasher<Account>()
        .HashPassword(new Account(), "DummyPasswordOnlyForTiming");

    internal static AccountDto Public(Account user) =>
        new(user.Id, user.Email, user.DisplayName, user.Role);

    internal async Task<(Guid Id, MailCode Mail)> Challenge(
        Account user, string purpose, CancellationToken ct)
    {
        var pending = await store.Table<AuthChallenge>()
            .Where(x => x.AccountId == user.Id && x.Purpose == purpose && !x.Closed)
            .ToListAsync(ct);

        foreach (var previous in pending)
            previous.Closed = true;

        var id = Guid.NewGuid();
        var code = RandomNumberGenerator.GetInt32(1_000_000)
            .ToString("D6", CultureInfo.InvariantCulture);

        store.Table<AuthChallenge>().Add(new AuthChallenge
        {
            Id = id,
            AccountId = user.Id,
            Purpose = purpose,
            Digest = Digest(id, code),
            ExpiresAt = DateTimeOffset.UtcNow.AddMinutes(10),
            Attempts = 0,
            Closed = false
        });

        return (id, new MailCode(user.Email, purpose, code));
    }

    private string Digest(Guid id, string code) =>
        Convert.ToHexString(HMACSHA256.HashData(
            options.OtpKey, Encoding.UTF8.GetBytes($"{id:D}:{code}")));

    internal bool Confirm(AuthChallenge? challenge, string? code)
    {
        if (challenge is null || challenge.Closed ||
            challenge.ExpiresAt <= DateTimeOffset.UtcNow ||
            challenge.Attempts >= 5 || !Rule.Otp(code))
            return false;

        challenge.Attempts++;

        var valid = CryptographicOperations.FixedTimeEquals(
            Convert.FromHexString(challenge.Digest),
            Convert.FromHexString(Digest(challenge.Id, code!)));

        if (valid || challenge.Attempts >= 5)
            challenge.Closed = true;

        return valid;
    }

    internal async Task<LoginResult> Login(LoginRequest request, CancellationToken ct)
    {
        var email = Rule.Email(request.Email);

        if (request.Password is not { Length: >= 1 and <= 128 })
            throw Rule.Bad("Nhập mật khẩu hợp lệ.");

        var candidate = await store.Table<Account>().AsNoTracking()
            .SingleOrDefaultAsync(x => x.Email == email, ct);

        var hash = candidate?.PasswordHash ?? DummyHash;

        if (hasher.VerifyHashedPassword(candidate ?? new Account(), hash, request.Password)
            == PasswordVerificationResult.Failed || candidate is null)
            return new(null, null, null, "invalid");

        return await store.Write<LoginResult>(async () =>
        {
            var user = await store.Account(candidate.Id, ct);

            if (user.Locked || user.PasswordHash != hash)
                return new(null, null, null, "invalid");

            if (!user.Verified)
                return new(null, null, null, "verify_email");

            if (user.Role == "ADMIN")
            {
                var challenge = await Challenge(user, "ADMIN", ct);
                return new(null, challenge.Id, challenge.Mail, "admin_otp");
            }

            return new(Issue(user, request.DeviceName), null, null, "ok");
        }, ct);
    }

    internal SessionDto Issue(Account user, string? deviceName)
    {
        var now = DateTimeOffset.UtcNow;
        var refresh = NewRefresh();

        var session = new DeviceSession
        {
            Id = Guid.NewGuid(),
            AccountId = user.Id,
            CreatedAt = now,
            SeenAt = now,
            ExpiresAt = now.AddDays(30),
            TokenHash = Rule.Hash(refresh),
            DeviceName = Rule.Text(
                string.IsNullOrWhiteSpace(deviceName) ? "Android" : deviceName,
                "Tên thiết bị", 100)
        };

        store.Table<DeviceSession>().Add(session);
        return Token(user, session, refresh);
    }

    internal static string NewRefresh() =>
        Convert.ToHexString(RandomNumberGenerator.GetBytes(32));

    internal SessionDto Token(Account user, DeviceSession session, string refresh)
    {
        var now = DateTimeOffset.UtcNow;
        var expires = now.AddMinutes(10);

        var claims = new Claim[]
        {
            new("sub", user.Id.ToString("D")),
            new("sid", session.Id.ToString("D")),
            new("role", user.Role),
            new("jti", Guid.NewGuid().ToString("D"))
        };

        var jwt = new JwtSecurityToken(
            options.Issuer,
            options.Audience,
            claims,
            now.UtcDateTime,
            expires.UtcDateTime,
            new SigningCredentials(
                new SymmetricSecurityKey(options.Key),
                SecurityAlgorithms.HmacSha256));

        return new(Public(user), new JwtSecurityTokenHandler().WriteToken(jwt),
            refresh, expires, session.Id);
    }

    internal bool Matches(Account user, string? password) =>
        password is { Length: >= 1 and <= 128 } &&
        hasher.VerifyHashedPassword(user, user.PasswordHash, password)
        != PasswordVerificationResult.Failed;

    internal string HashPassword(Account user, string password) =>
        hasher.HashPassword(user, password);

    internal async Task RevokeAll(Guid id, CancellationToken ct)
    {
        var active = await store.Table<DeviceSession>()
            .Where(x => x.AccountId == id && x.RevokedAt == null)
            .ToListAsync(ct);

        foreach (var session in active)
            session.RevokedAt = DateTimeOffset.UtcNow;
    }

    internal async Task CloseChallenges(Guid id, CancellationToken ct)
    {
        var open = await store.Table<AuthChallenge>()
            .Where(x => x.AccountId == id && !x.Closed)
            .ToListAsync(ct);

        foreach (var challenge in open)
            challenge.Closed = true;
    }

    public async Task SeedAdmin(CancellationToken ct)
    {
        var email = Rule.Email(cfg["SeedAdmin:Email"]);
        var password = Rule.Password(cfg["SeedAdmin:Password"]);

        await store.Write(async () =>
        {
            var existing = await store.Table<Account>()
                .SingleOrDefaultAsync(x => x.Email == email, ct);

            if (existing is not null)
            {
                if (existing.Role != "ADMIN")
                    throw Rule.Conflict("Email đã thuộc tài khoản người dùng.");

                return true;
            }

            var admin = new Account
            {
                Id = Guid.NewGuid(),
                Email = email,
                DisplayName = "Quản trị viên",
                Role = "ADMIN",
                Verified = true,
                CreatedAt = DateTimeOffset.UtcNow
            };

            admin.PasswordHash = HashPassword(admin, password);
            store.Table<Account>().Add(admin);
            return true;
        }, ct);
    }
}
