using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class AuditEvent
{
    public long Id { get; set; }

    public Guid ActorId { get; set; }

    public string Action { get; set; } = null!;

    public string Target { get; set; } = null!;

    public DateTimeOffset CreatedAt { get; set; }

    public virtual Account Actor { get; set; } = null!;
}
