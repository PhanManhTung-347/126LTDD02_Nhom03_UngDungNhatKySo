using System.Globalization;
using System.Security.Claims;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed record GroupRequest(string? Name, string? Type);

public sealed record InviteRequest(string? Email);

public sealed record ReplyRequest(bool Accept);

public sealed record GrantRequest(Guid[]? GroupIds, string? Permission);

public sealed record HeartRequest(bool Active);

public sealed record MessageRequest(Guid MessageId, string? Text, bool Contribution);

public sealed record MarkReadRequest(long[]? Ids);

public sealed record SharedRefDto(string Kind, Guid Id);

public sealed record PersonDto(Guid Id, string Name, string Email = "");
