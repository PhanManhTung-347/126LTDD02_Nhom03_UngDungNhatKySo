using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class AuthChallenge
{
    public Guid Id { get; set; }

    public Guid AccountId { get; set; }

    public string Purpose { get; set; } = null!;

    public string Digest { get; set; } = null!;

    public DateTimeOffset ExpiresAt { get; set; }

    public int Attempts { get; set; }

    public bool Closed { get; set; }

    public virtual Account Account { get; set; } = null!;
}
