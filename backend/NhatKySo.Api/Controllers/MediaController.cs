using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace NhatKySo.Api;

[ApiController]
public sealed class MediaController : ControllerBase
{
    [HttpGet("/api/media/usage")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Usage([FromServices] Store s, CancellationToken ct)
        => MediaService.Usage(User, s, ct);

    [HttpPost("/api/media/cleanup")]
    [Authorize(Roles = "USER")]
    public Task<IResult> Cleanup([FromBody] CleanupMediaRequest request, [FromServices] Store s, CancellationToken ct)
        => MediaService.Cleanup(request, User, s, ct);
}
