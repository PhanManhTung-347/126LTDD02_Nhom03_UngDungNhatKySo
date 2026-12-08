using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class DeviceSession
{
    public Guid Id { get; set; }

    public Guid AccountId { get; set; }

    public string DeviceName { get; set; } = null!;

    public string TokenHash { get; set; } = null!;

    public DateTimeOffset CreatedAt { get; set; }

    public DateTimeOffset SeenAt { get; set; }

    public DateTimeOffset ExpiresAt { get; set; }

    public DateTimeOffset? RevokedAt { get; set; }

    public virtual Account Account { get; set; } = null!;
}
