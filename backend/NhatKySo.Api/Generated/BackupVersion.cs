using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class BackupVersion
{
    public Guid Id { get; set; }

    public Guid AccountId { get; set; }

    public string Status { get; set; } = null!;

    public int ByteCount { get; set; }

    public string? Snapshot { get; set; }

    public string? Error { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public virtual Account Account { get; set; } = null!;
}
