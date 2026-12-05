using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;

namespace NhatKySo.Api;

[ApiController]
public sealed class AiController : ControllerBase
{
    [HttpPost("/api/ai/context")]
    [Authorize(Roles = "USER")]
    [EnableRateLimiting("ai")]
    public Task<IResult> PrepareContext([FromBody] AiRequest request, [FromServices] Store s, CancellationToken ct)
        => AiService.PrepareContext(request, User, s, ct);

    [HttpPost("/api/ai/suggestions")]
    [Authorize(Roles = "USER")]
    [EnableRateLimiting("ai")]
    public Task<IResult> Suggest([FromBody] AiRequest r, [FromServices] Store s, [FromServices] AiClient client, CancellationToken ct)
        => AiService.Suggest(r, User, s, client, ct);
}
