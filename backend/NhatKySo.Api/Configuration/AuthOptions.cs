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

public sealed record AuthOptions(string Issuer, string Audience, byte[] Key, byte[] OtpKey)
{
    public static AuthOptions Load(IConfiguration cfg) => new(
        cfg["Auth:Issuer"] ?? "NhatKySo.Api",
        cfg["Auth:Audience"] ?? "NhatKySo.Android",
        ReadKey(cfg, "Auth:JwtKey"),
        ReadKey(cfg, "Auth:OtpKey"));

    private static byte[] ReadKey(IConfiguration cfg, string name)
    {
        var key = Convert.FromBase64String(
            cfg[name] ?? throw new InvalidOperationException($"Thiếu {name}."));

        return key.Length >= 32
            ? key
            : throw new InvalidOperationException($"{name} cần tối thiểu 32 byte ngẫu nhiên.");
    }
}
