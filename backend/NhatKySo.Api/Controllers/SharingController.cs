using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace NhatKySo.Api;

[ApiController]
public sealed class SharingController : ControllerBase
{
    [HttpGet("/api/sharing/state")]
    [Authorize(Roles = "USER")]
    public Task<IResult> State([FromQuery] int? limit, [FromServices] Store s, CancellationToken ct)
        => SharingService.State(limit, User, s, ct);

    [HttpPost("/api/sharing/groups")]
    [Authorize(Roles = "USER")]
    public Task<IResult> NewGroup([FromBody] GroupRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.NewGroup(r, User, s, ct);

    [HttpPost("/api/sharing/groups/{id:guid}/invitations")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Invite([FromRoute] Guid id, [FromBody] InviteRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.Invite(id, r, User, s, ct);

    [HttpPatch("/api/sharing/invitations/{id:guid}")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Reply([FromRoute] Guid id, [FromBody] ReplyRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.Reply(id, r, User, s, ct);

    [HttpDelete("/api/sharing/groups/{id:guid}/members/{member:guid}")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Remove([FromRoute] Guid id, [FromRoute] Guid member, [FromServices] Store s, CancellationToken ct)
        => SharingService.Remove(id, member, User, s, ct);

    [HttpPut("/api/sharing/posts/{id:guid}/grants")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Grant([FromRoute] Guid id, [FromBody] GrantRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.Grant(id, r, User, s, ct);

    [HttpDelete("/api/sharing/posts/{id:guid}/grants")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Revoke([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => SharingService.Revoke(id, User, s, ct);

    [HttpGet("/api/sharing/posts/{id:guid}")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Post([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => SharingService.Post(id, User, s, ct);

    [HttpPut("/api/sharing/posts/{id:guid}/heart")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Heart([FromRoute] Guid id, [FromBody] HeartRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.Heart(id, r, User, s, ct);

    [HttpPost("/api/sharing/posts/{id:guid}/messages")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Message([FromRoute] Guid id, [FromBody] MessageRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.Message(id, r, User, s, ct);

    [HttpGet("/api/notifications")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Notifications([FromQuery] long? before, [FromQuery] int? limit, [FromServices] Store s, CancellationToken ct)
        => SharingService.Notifications(before, limit, User, s, ct);

    [HttpPatch("/api/notifications/read")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Read([FromBody] MarkReadRequest r, [FromServices] Store s, CancellationToken ct)
        => SharingService.Read(r, User, s, ct);
}
