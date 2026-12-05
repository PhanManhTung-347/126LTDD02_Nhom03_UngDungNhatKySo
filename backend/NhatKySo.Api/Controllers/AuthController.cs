using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace NhatKySo.Api;

[ApiController]
public sealed class AuthController : ControllerBase
{
    [HttpPost("/api/auth/register")]
    [EnableRateLimiting("auth")]
    public Task<IResult> Register([FromBody] RegisterRequest r, [FromServices] Store s, [FromServices] Accounts a, [FromServices] VerificationMail m, CancellationToken ct)
        => AuthService.Register(r, s, a, m, ct);

    [HttpPost("/api/auth/resend-verification")]
    [EnableRateLimiting("auth")]
    public Task<IResult> ResendVerification([FromBody] EmailRequest r, [FromServices] Store s, [FromServices] Accounts a, [FromServices] VerificationMail m, CancellationToken ct)
        => AuthService.ResendVerification(r, s, a, m, ct);

    [HttpPost("/api/auth/verify-email")]
    [EnableRateLimiting("auth")]
    public Task<IResult> VerifyEmail([FromBody] ConfirmRequest r, [FromServices] Store s, [FromServices] Accounts a, CancellationToken ct)
        => AuthService.VerifyEmail(r, s, a, ct);

    [HttpPost("/api/auth/forgot-password")]
    [EnableRateLimiting("auth")]
    public Task<IResult> ForgotPassword([FromBody] EmailRequest r, [FromServices] Store s, [FromServices] Accounts a, [FromServices] VerificationMail m, CancellationToken ct)
        => AuthService.ForgotPassword(r, s, a, m, ct);

    [HttpPost("/api/auth/reset-password")]
    [EnableRateLimiting("auth")]
    public Task<IResult> ResetPassword([FromBody] ConfirmRequest r, [FromServices] Store s, [FromServices] Accounts a, CancellationToken ct)
        => AuthService.ResetPassword(r, s, a, ct);

    [HttpPost("/api/auth/login")]
    [EnableRateLimiting("auth")]
    public Task<IResult> Login([FromBody] LoginRequest r, [FromServices] Accounts a, [FromServices] VerificationMail m, CancellationToken ct)
        => AuthService.Login(r, a, m, ct);

    [HttpPost("/api/auth/google")]
    [EnableRateLimiting("auth")]
    public Task<IResult> GoogleLogin([FromBody] GoogleLoginRequest request, [FromServices] IConfiguration configuration, [FromServices] Store store, [FromServices] Accounts accounts, [FromServices] VerificationMail welcomeMail, CancellationToken ct)
        => AuthService.GoogleLogin(request, configuration, store, accounts, welcomeMail, ct);

    [HttpPost("/api/auth/admin-otp")]
    [EnableRateLimiting("auth")]
    public Task<IResult> AdminOtp([FromBody] AdminCodeRequest r, [FromServices] Store s, [FromServices] Accounts a, CancellationToken ct)
        => AuthService.AdminOtp(r, s, a, ct);

    [HttpPost("/api/auth/refresh")]
    [EnableRateLimiting("auth")]
    public Task<IResult> Refresh([FromBody] RefreshRequest r, [FromServices] Store s, [FromServices] Accounts a, CancellationToken ct)
        => AuthService.Refresh(r, s, a, ct);

    [HttpPost("/api/auth/logout")]
    [EnableRateLimiting("auth")]
    public Task<IResult> Logout([FromBody] RefreshRequest r, [FromServices] Store s, CancellationToken ct)
        => AuthService.Logout(r, s, ct);

    [HttpPost("/api/auth/change-password")]
    [Authorize]
    [EnableRateLimiting("auth")]
    public Task<IResult> ChangePassword([FromBody] ChangePasswordRequest r, [FromServices] Store s, [FromServices] Accounts a, CancellationToken ct)
        => AuthService.ChangePassword(r, User, s, a, ct);

    [HttpGet("/api/auth/me")]
    [Authorize]
    public Task<IResult> GetProfile([FromServices] Store s, CancellationToken ct)
        => AuthService.GetProfile(User, s, ct);
}
