using System.Security.Claims;
using System.Text;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed record LockRequest(bool Locked, string? Reason);

public sealed record PolicyRequest(int QuotaMb, int MaxVersions, int RetentionDays, int WarningPercent);

public sealed record RestoreRequest(long ExpectedSyncVersion);
