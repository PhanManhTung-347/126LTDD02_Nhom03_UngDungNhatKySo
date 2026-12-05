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

public static class AuthService
{


    internal static async Task<IResult> Register(
        RegisterRequest r, Store s, Accounts a, VerificationMail m, CancellationToken ct)
    {
        var email = Rule.Email(r.Email);
        var name = Rule.PersonName(r.Name);
        var password = Rule.Password(r.Password);

        var user = new Account
        {
            Id = Guid.NewGuid(),
            Email = email,
            DisplayName = name,
            Role = "USER",
            CreatedAt = DateTimeOffset.UtcNow
        };

        user.PasswordHash = a.HashPassword(user, password);

        var code = await s.Write<MailCode?>(async () =>
        {
            if (await s.Table<Account>().AnyAsync(x => x.Email == email, ct))
                return null;

            s.Table<Account>().Add(user);
            return (await a.Challenge(user, "VERIFY", ct)).Mail;
        }, ct);

        if (code is not null)
            await m.Send(code.Email, code.Purpose, code.Code, ct);

        return Results.Accepted(value: new
        {
            next = "VERIFY_EMAIL",
            message = "Nếu email đủ điều kiện, mã xác thực đã được gửi. Hãy kiểm tra email trước khi đăng nhập."
        });
    }

    private static async Task<IResult> RequestCode(
        EmailRequest r, string purpose, Store s, Accounts a, VerificationMail m,
        CancellationToken ct)
    {
        var email = Rule.Email(r.Email);

        var code = await s.Write<MailCode?>(async () =>
        {
            var user = await s.Table<Account>()
                .SingleOrDefaultAsync(x => x.Email == email && !x.Locked, ct);

            if (user is null ||
                (purpose == "VERIFY" && user.Verified) ||
                (purpose == "RESET" && !user.Verified))
                return null;

            return (await a.Challenge(user, purpose, ct)).Mail;
        }, ct);

        if (code is not null)
            await m.Send(code.Email, code.Purpose, code.Code, ct);

        return Results.Accepted(value: new
        {
            next = purpose == "VERIFY" ? "VERIFY_EMAIL" : "RESET_PASSWORD",
            message = "Nếu email đủ điều kiện, mã xác thực đã được gửi. Hãy kiểm tra hộp thư."
        });
    }

    private static async Task<IResult> Confirm(
        ConfirmRequest r, string purpose, Store s, Accounts a, CancellationToken ct)
    {
        var email = Rule.Email(r.Email);
        var password = purpose == "RESET" ? Rule.Password(r.NewPassword) : null;

        var ok = await s.Write(async () =>
        {
            var user = await s.Table<Account>()
                .SingleOrDefaultAsync(x => x.Email == email && !x.Locked, ct);

            if (user is null)
                return false;

            var challenge = await s.Table<AuthChallenge>().SingleOrDefaultAsync(
                x => x.AccountId == user.Id && x.Purpose == purpose && !x.Closed, ct);

            if (!a.Confirm(challenge, r.Code))
                return false;

            if (password is null)
            {
                user.Verified = true;
            }
            else
            {
                user.PasswordHash = a.HashPassword(user, password);
                await a.RevokeAll(user.Id, ct);
                await a.CloseChallenges(user.Id, ct);
            }

            return true;
        }, ct);

        return ok
            ? Results.NoContent()
            : Results.Problem(statusCode: 400, title: "invalid_code",
                detail: "Mã sai hoặc đã hết hạn.");
    }

    internal static async Task<IResult> Login(
        LoginRequest r, Accounts a, VerificationMail m, CancellationToken ct)
    {
        var result = await a.Login(r, ct);

        if (result.State == "invalid")
            return Results.Unauthorized();

        if (result.State == "verify_email")
            return Results.Problem(statusCode: 403, title: "verify_email",
                detail: "Tài khoản chưa xác thực email. Hãy nhập mã đã nhận hoặc yêu cầu gửi lại mã.",
                extensions: new Dictionary<string, object?> { ["next"] = "VERIFY_EMAIL" });

        if (result.Mail is { } mail)
        {
            await m.Send(mail.Email, mail.Purpose, mail.Code, ct);
            return Results.Accepted(value: new
            {
                next = "ADMIN_OTP",
                challengeId = result.ChallengeId
            });
        }

        return Results.Ok(result.Session);
    }

    internal static async Task<IResult> GoogleLogin(
        GoogleLoginRequest request,
        IConfiguration configuration,
        Store store,
        Accounts accounts,
        VerificationMail welcomeMail,
        CancellationToken ct)
    {
        if (request.IdToken is not { Length: > 0 and <= 8192 })
            return Results.BadRequest(new { message = "Thiếu Google ID token hợp lệ." });

        var clientId = configuration["GoogleAuth:WebClientId"];
        if (string.IsNullOrWhiteSpace(clientId))
            return Results.Problem(
                detail: "Backend chưa cấu hình GoogleAuth:WebClientId.",
                statusCode: 503);

        GoogleJsonWebSignature.Payload google;
        try
        {
            google = await GoogleJsonWebSignature.ValidateAsync(
                request.IdToken,
                new GoogleJsonWebSignature.ValidationSettings
                {
                    Audience = new[] { clientId }
                });
        }
        catch (InvalidJwtException)
        {
            return Results.Unauthorized();
        }

        var googleSubject = google.Subject;
        if (string.IsNullOrWhiteSpace(googleSubject) ||
            googleSubject.Length > 255 ||
            !google.EmailVerified ||
            string.IsNullOrWhiteSpace(google.Email))
        {
            return Results.Unauthorized();
        }

        var email = Rule.Email(google.Email);

        // Google có thẩm quyền xác nhận địa chỉ Gmail và Workspace.
        if (!email.EndsWith("@gmail.com", StringComparison.OrdinalIgnoreCase) &&
            string.IsNullOrWhiteSpace(google.HostedDomain))
        {
            return Results.Problem(
                detail: "Hãy dùng Gmail hoặc tài khoản Google Workspace.",
                statusCode: 403);
        }

        (string Email, string DisplayName)? newGoogleAccount = null;

        var result = await store.Write<IResult>(async () =>
        {
            var user = await store.Table<Account>()
                .SingleOrDefaultAsync(x => x.GoogleSubject == googleSubject, ct);

            if (user is null)
            {
                var emailExists = await store.Table<Account>()
                    .AnyAsync(x => x.Email == email, ct);

                if (emailExists)
                    return Results.Problem(
                        title: "account_email_exists",
                        detail: "Email đã có tài khoản Nhật Ký Số. Hãy đăng nhập theo cách cũ.",
                        statusCode: 409);

                var name = string.IsNullOrWhiteSpace(google.Name)
                    ? "Người dùng Google"
                    : google.Name.Trim();

                user = new Account
                {
                    Id = Guid.NewGuid(),
                    Email = email,
                    DisplayName = name.Length > 80 ? name[..80] : name,
                    Role = "USER",
                    Verified = true,
                    CreatedAt = DateTimeOffset.UtcNow,
                    GoogleSubject = googleSubject
                };

                user.PasswordHash = accounts.HashPassword(
                    user, Convert.ToHexString(RandomNumberGenerator.GetBytes(32)));

                store.Table<Account>().Add(user);
                newGoogleAccount = (user.Email, user.DisplayName);
            }

            if (user.Locked || !user.Verified || user.Role != "USER")
                return Results.Unauthorized();

            return Results.Ok(accounts.Issue(user, request.DeviceName));
        }, ct);

        if (newGoogleAccount is { } account)
            await welcomeMail.SendGoogleWelcome(account.Email, account.DisplayName);

        return result;
    }

    internal static async Task<IResult> AdminOtp(
        AdminCodeRequest r, Store s, Accounts a, CancellationToken ct)
    {
        var result = await s.Write<SessionDto?>(async () =>
        {
            var challenge = await s.Table<AuthChallenge>().SingleOrDefaultAsync(
                x => x.Id == r.ChallengeId && x.Purpose == "ADMIN", ct);

            if (challenge is null)
                return null;

            var user = await s.Account(challenge.AccountId, ct);

            if (user.Role != "ADMIN" || user.Locked || !user.Verified ||
                !a.Confirm(challenge, r.Code))
                return null;

            return a.Issue(user, r.DeviceName);
        }, ct);

        return result is null ? Results.Unauthorized() : Results.Ok(result);
    }

    internal static async Task<IResult> Refresh(
        RefreshRequest r, Store s, Accounts a, CancellationToken ct)
    {
        if (r.RefreshToken is not { Length: 64 })
            return Results.Unauthorized();

        var hash = Rule.Hash(r.RefreshToken);

        var result = await s.Write<SessionDto?>(async () =>
        {
            var now = DateTimeOffset.UtcNow;
            var device = await s.Table<DeviceSession>().SingleOrDefaultAsync(
                x => x.TokenHash == hash && x.RevokedAt == null && x.ExpiresAt > now, ct);

            if (device is null)
                return null;

            var user = await s.Account(device.AccountId, ct);

            if (user.Locked || !user.Verified)
                return null;

            var refresh = Accounts.NewRefresh();
            device.TokenHash = Rule.Hash(refresh);
            device.SeenAt = now;

            return a.Token(user, device, refresh);
        }, ct);

        return result is null ? Results.Unauthorized() : Results.Ok(result);
    }

    internal static async Task<IResult> ChangePassword(
        ChangePasswordRequest r, ClaimsPrincipal principal,
        Store s, Accounts a, CancellationToken ct)
    {
        var next = Rule.Password(r.NewPassword);
        var accountId = Rule.User(principal);

        var changed = await s.Write(async () =>
        {
            var user = await s.Account(accountId, ct);

            if (!a.Matches(user, r.CurrentPassword))
                return false;

            user.PasswordHash = a.HashPassword(user, next);
            await a.RevokeAll(accountId, ct);
            await a.CloseChallenges(accountId, ct);
            s.Audit(accountId, "PASSWORD_CHANGE", accountId.ToString("D"));
            return true;
        }, ct);

        return changed
            ? Results.NoContent()
            : Results.Problem(statusCode: 400, title: "invalid_password");
    }

    internal static async Task<IResult> Logout(RefreshRequest r, Store s, CancellationToken ct)
    {
        if (r.RefreshToken is { Length: 64 })
        {
            var hash = Rule.Hash(r.RefreshToken);

            await s.Write(async () =>
            {
                var session = await s.Table<DeviceSession>().SingleOrDefaultAsync(
                    x => x.TokenHash == hash && x.RevokedAt == null, ct);

                if (session is not null)
                    session.RevokedAt = DateTimeOffset.UtcNow;

                return true;
            }, ct);
        }

        return Results.NoContent();
    }
    internal static Task<IResult> ResendVerification(EmailRequest r, Store s, Accounts a, VerificationMail m, CancellationToken ct)
        => RequestCode(r, "VERIFY", s, a, m, ct);
    internal static Task<IResult> VerifyEmail(ConfirmRequest r, Store s, Accounts a, CancellationToken ct)
        => Confirm(r, "VERIFY", s, a, ct);
    internal static Task<IResult> ForgotPassword(EmailRequest r, Store s, Accounts a, VerificationMail m, CancellationToken ct)
        => RequestCode(r, "RESET", s, a, m, ct);
    internal static Task<IResult> ResetPassword(ConfirmRequest r, Store s, Accounts a, CancellationToken ct)
        => Confirm(r, "RESET", s, a, ct);
    internal static async Task<IResult> GetProfile(ClaimsPrincipal principal, Store s, CancellationToken ct)
        => Results.Ok(Accounts.Public(await s.Account(Rule.User(principal), ct)));
}
