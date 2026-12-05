using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public static class Rule
{
    public static readonly JsonSerializerOptions Json = new(JsonSerializerDefaults.Web);

    private static readonly Regex EmailPattern = new(
        @"\A[A-Z0-9!#$%&'*+/=?^`{|}~-]+(?:\.[A-Z0-9!#$%&'*+/=?^`{|}~-]+)*@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+\z",
        RegexOptions.IgnoreCase | RegexOptions.CultureInvariant | RegexOptions.NonBacktracking);

    private static readonly Regex NamePattern = new(
        @"\A[\p{L}\p{M}]+(?:(?: +|[-'’])[\p{L}\p{M}]+)*\z",
        RegexOptions.NonBacktracking);

    private static readonly Regex OtpPattern = new(
        @"\A[0-9]{6}\z", RegexOptions.NonBacktracking);

    public static ApiError Bad(string message) => new(400, "invalid_input", message);

    public static ApiError Denied() =>
        new(403, "forbidden", "Bạn không có quyền thực hiện thao tác.");

    public static ApiError Missing() =>
        new(404, "not_found", "Không tìm thấy dữ liệu.");

    public static ApiError Conflict(string message) => new(409, "conflict", message);

    public static Guid User(ClaimsPrincipal user) =>
        Guid.Parse(user.FindFirstValue("sub")!);

    public static Guid Session(ClaimsPrincipal user) =>
        Guid.Parse(user.FindFirstValue("sid")!);

    public static bool Otp(string? value) =>
        value is { Length: 6 } && OtpPattern.IsMatch(value);

    public static string Text(
        string? value, string label, int limit, bool required = true, bool multi = false)
    {
        if (value is not null &&
            value.Any(c => char.IsControl(c) && (!multi || c is not ('\r' or '\n' or '\t'))))
            throw Bad($"{label} chứa ký tự điều khiển.");

        var text = (value ?? "").Trim().Normalize(NormalizationForm.FormC);

        if ((required && text.Length == 0) || text.Length > limit)
            throw Bad($"{label} phải có độ dài {(required ? "1" : "0")}–{limit} ký tự.");

        return text;
    }

    public static string Email(string? value)
    {
        var email = (value ?? "").Trim().ToLowerInvariant();

        if (email.Length > 254 || email.IndexOf('@') > 64 || !EmailPattern.IsMatch(email))
            throw Bad("Email chưa đúng định dạng.");

        return email;
    }

    public static string PersonName(string? value)
    {
        var name = Text(value, "Họ tên", 80);

        return NamePattern.IsMatch(name)
            ? name
            : throw Bad("Họ tên chỉ dùng chữ, khoảng trắng, gạch nối hoặc dấu nháy.");
    }

    public static string Password(string? value) =>
        value is { Length: >= 12 and <= 128 } &&
        !string.IsNullOrWhiteSpace(value) &&
        !value.Any(char.IsControl)
            ? value
            : throw Bad("Mật khẩu phải có từ 12 đến 128 ký tự hợp lệ.");

    public static string Hash(string value) =>
        Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(value)));

    public static Guid Id(Guid id) =>
        id != Guid.Empty ? id : throw Bad("ID không hợp lệ.");

    public static string Choice(string? value, params string[] allowed) =>
        value is not null && allowed.Contains(value, StringComparer.Ordinal)
            ? value
            : throw Bad("Giá trị không nằm trong danh sách cho phép.");

    public static int Take(int? value, int limit = 100) =>
        Math.Clamp(value ?? 30, 1, limit);

    public static JsonElement Read(string payload) =>
        JsonSerializer.Deserialize<JsonElement>(payload, Json);

    public static string JsonText(
        JsonElement value, string key, int max,
        bool required = true, bool multiline = false)
    {
        if (value.TryGetProperty(key, out var p) &&
            p.ValueKind is not (JsonValueKind.String or JsonValueKind.Null))
            throw Bad($"{key} phải là chuỗi.");

        return Text(p.ValueKind == JsonValueKind.String ? p.GetString() : null,
            key, max, required, multiline);
    }

    public static Guid? Ref(JsonElement value, string key, bool required)
    {
        if (value.TryGetProperty(key, out var p) &&
            p.ValueKind == JsonValueKind.String &&
            p.TryGetGuid(out var id) && id != Guid.Empty)
            return id;

        if (!required && p.ValueKind is JsonValueKind.Null or JsonValueKind.Undefined)
            return null;

        throw Bad($"{key} phải là UUID.");
    }

    public static long Ms(JsonElement value, string key)
    {
        if (value.TryGetProperty(key, out var p) &&
            p.ValueKind == JsonValueKind.Number &&
            p.TryGetInt64(out var ms) && ms is > 0 and <= 253402300799999)
            return ms;

        throw Bad($"{key} phải là Unix milliseconds hợp lệ.");
    }
}
