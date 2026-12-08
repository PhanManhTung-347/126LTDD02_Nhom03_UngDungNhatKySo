using System.Security.Claims;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed class ApiError(
    int status,
    string code,
    string message,
    Dictionary<string, object?>? info = null
) : Exception(message)
{
    public int Status { get; } = status;
    public string Code { get; } = code;
    public Dictionary<string, object?>? Info { get; } = info;
}
