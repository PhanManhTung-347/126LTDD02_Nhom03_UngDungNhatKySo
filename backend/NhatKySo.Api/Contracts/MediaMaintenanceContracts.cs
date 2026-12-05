using System.Security.Claims;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed record CleanupMediaRequest(bool DryRun = true);
