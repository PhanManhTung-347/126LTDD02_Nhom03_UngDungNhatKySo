using Microsoft.AspNetCore.Mvc;

namespace NhatKySo.Api;

[ApiController]
public sealed class HealthController : ControllerBase
{
    [HttpGet("/api/health")]
    public async Task<IResult> Check([FromServices] NhatKySoContext db, CancellationToken ct)
        => await db.Database.CanConnectAsync(ct)
            ? Results.Ok(new { database = "ok" })
            : Results.StatusCode(503);
}
