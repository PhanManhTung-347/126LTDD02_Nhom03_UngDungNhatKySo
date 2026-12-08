using System.Security.Claims;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public sealed record ChangeRequest(Guid OperationId, Guid Id, string? Kind, long BaseVersion,
    bool Delete, DateOnly? LocalDay, JsonElement Data, Guid[]? MediaIds);

public sealed record ItemDto(Guid Id, string Kind, DateOnly? LocalDay,
    bool IsDeleted, long Version, DateTimeOffset UpdatedAt, JsonElement? Data, Guid[] MediaIds);
