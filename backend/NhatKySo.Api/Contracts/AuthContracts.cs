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

public sealed record RegisterRequest(string? Name, string? Email, string? Password);

public sealed record LoginRequest(string? Email, string? Password, string? DeviceName);

public sealed record ConfirmRequest(string? Email, string? Code, string? NewPassword);

public sealed record EmailRequest(string? Email);

public sealed record AdminCodeRequest(Guid ChallengeId, string? Code, string? DeviceName);

public sealed record ChangePasswordRequest(string? CurrentPassword, string? NewPassword);

public sealed record RefreshRequest(string? RefreshToken);

public sealed record AccountDto(Guid Id, string Email, string DisplayName, string Role);

public sealed record GoogleLoginRequest(string? IdToken, string? DeviceName);

public sealed record SessionDto(
    AccountDto User,
    string AccessToken,
    string RefreshToken,
    DateTimeOffset AccessExpiresAt,
    Guid SessionId);

internal sealed record MailCode(string Email, string Purpose, string Code);

internal sealed record LoginResult(
    SessionDto? Session, Guid? ChallengeId, MailCode? Mail, string State);
