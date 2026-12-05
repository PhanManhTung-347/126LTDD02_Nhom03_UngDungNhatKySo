using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace NhatKySo.Api;

[ApiController]
public sealed class AdminController : ControllerBase
{
    [HttpGet("/api/backups")]
    [Authorize(Roles = "USER")]
    public Task<IResult> MyBackups([FromServices] Store s, CancellationToken ct)
        => AdminService.MyBackups(User, s, ct);

    [HttpPost("/api/backups")]
    [Authorize(Roles = "USER")]
    public Task<IResult> CreateMyBackup([FromServices] Store s, CancellationToken ct)
        => AdminService.CreateMyBackup(User, s, ct);

    [HttpPost("/api/backups/{id:guid}/restore")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Restore([FromRoute] Guid id, [FromBody] RestoreRequest request, [FromServices] Store s, CancellationToken ct)
        => AdminService.Restore(id, request, User, s, ct);

    [HttpGet("/api/devices")]
    [Authorize(Roles = "USER")]
    public Task<IResult> GetDevices([FromServices] Store s, CancellationToken ct)
        => AdminService.GetDevices(User, s, ct);

    [HttpDelete("/api/devices/{session:guid}")]
    [Authorize(Roles = "USER")]
    public Task<IResult> RevokeMyDevice([FromRoute] Guid session, [FromServices] Store s, CancellationToken ct)
        => AdminService.RevokeMyDevice(session, User, s, ct);

    [HttpGet("/api/admin/overview")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> Overview([FromServices] Store s, CancellationToken ct)
        => AdminService.Overview(s, ct);

    [HttpGet("/api/admin/statistics")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> Statistics([FromQuery] int? days, [FromServices] Store s, CancellationToken ct)
        => AdminService.Statistics(days, s, ct);

    [HttpGet("/api/admin/accounts")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> AccountsList([FromQuery] string? query, [FromQuery] bool? locked, [FromQuery] int? offset, [FromQuery] int? limit, [FromServices] Store s, CancellationToken ct)
        => AdminService.AccountsList(query, locked, offset, limit, s, ct);

    [HttpGet("/api/admin/accounts/{id:guid}")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> AccountDetail([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => AdminService.AccountDetail(id, s, ct);

    [HttpPatch("/api/admin/accounts/{id:guid}/lock")]
    [HttpPut("/api/admin/accounts/{id:guid}/lock")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> Lock([FromRoute] Guid id, [FromBody] LockRequest r, [FromServices] Store s, [FromServices] Accounts a, CancellationToken ct)
        => AdminService.Lock(id, r, User, s, a, ct);

    [HttpGet("/api/admin/accounts/{id:guid}/devices")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> ListAccountDevices([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => AdminService.ListAccountDevices(id, s, ct);

    [HttpDelete("/api/admin/accounts/{id:guid}/devices/{session:guid}")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> RevokeAccountDevice([FromRoute] Guid id, [FromRoute] Guid session, [FromServices] Store s, CancellationToken ct)
        => AdminService.RevokeAccountDevice(id, session, User, s, ct);

    [HttpGet("/api/admin/backups")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> BackupList([FromQuery] Guid? accountId, [FromQuery] string? status, [FromQuery] int? offset, [FromQuery] int? limit, [FromServices] Store s, CancellationToken ct)
        => AdminService.BackupList(accountId, status, offset, limit, s, ct);

    [HttpGet("/api/admin/backups/{id:guid}")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> BackupDetail([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => AdminService.BackupDetail(id, s, ct);

    [HttpPost("/api/admin/backups/{id:guid}/retry")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> Retry([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => AdminService.Retry(id, User, s, ct);

    [HttpDelete("/api/admin/backups/{id:guid}")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> DeleteBackup([FromRoute] Guid id, [FromServices] Store s, CancellationToken ct)
        => AdminService.DeleteBackup(id, User, s, ct);

    [HttpGet("/api/admin/backup-policy")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> GetBackupPolicy([FromServices] Store s, CancellationToken ct)
        => AdminService.GetBackupPolicy(s, ct);

    [HttpPut("/api/admin/backup-policy")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> Policy([FromBody] PolicyRequest r, [FromServices] Store s, CancellationToken ct)
        => AdminService.Policy(r, User, s, ct);

    [HttpGet("/api/admin/audit")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> Audit([FromQuery] string? q, [FromQuery] long? before, [FromQuery] int? limit, [FromServices] Store s, CancellationToken ct)
        => AdminService.Audit(q, before, limit, s, ct);

    [HttpGet("/api/admin/audit/{id:long}")]
    [Authorize(Roles = "ADMIN")]
    public Task<IResult> AuditDetail([FromRoute] long id, [FromServices] Store s, CancellationToken ct)
        => AdminService.AuditDetail(id, s, ct);
}
