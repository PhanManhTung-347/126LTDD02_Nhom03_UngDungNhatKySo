using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace NhatKySo.Api;

[ApiController]
public sealed class PersonalController : ControllerBase
{
    [HttpGet("/api/sync/changes")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Pull([FromQuery] long? cursor, [FromQuery] int? limit, [FromServices] Store s, CancellationToken ct)
        => PersonalService.Pull(cursor, limit, User, s, ct);

    [HttpPost("/api/sync/changes")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Push([FromBody] ChangeRequest change, [FromServices] Store s, CancellationToken ct)
        => PersonalService.Push(change, User, s, ct);

    [HttpGet("/api/items/{id:guid}")]
    [Authorize(Roles = "USER")]
    public Task<IResult> GetItem([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => PersonalService.GetItem(id, User, s, ct);

    [HttpGet("/api/items")]
    [Authorize(Roles = "USER")]
    public Task<IResult> ListItems([FromQuery] string? kind, [FromQuery] int? limit, [FromQuery] long? before, [FromServices] Store s, CancellationToken ct)
        => PersonalService.ListItems(kind, limit, before, User, s, ct);

    [HttpPost("/api/media")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Upload(IFormFile file, [FromQuery] Guid? mediaId, [FromServices] Store s, CancellationToken ct)
        => PersonalService.Upload(file, mediaId, User, s, ct);

    [HttpGet("/api/media/{id:guid}")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Download([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => PersonalService.Download(id, User, s, HttpContext, ct);
}
