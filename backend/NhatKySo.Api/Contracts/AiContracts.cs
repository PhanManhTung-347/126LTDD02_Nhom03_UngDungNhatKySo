using System.Net;
using System.Net.Http.Json;
using System.Security.Claims;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed record AiRequest(string? Task, Guid? SourceId, string? Title, string? Body,
    DateOnly? FromDay, DateOnly? ToDay, bool Consent = false);

public sealed record AiSuggestion(string Title = "", string Body = "", string[]? Options = null);
