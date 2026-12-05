using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class SyncOperation
{
    public Guid AccountId { get; set; }

    public Guid Id { get; set; }

    public string RequestHash { get; set; } = null!;

    public Guid ItemId { get; set; }

    public long AppliedVersion { get; set; }

    public virtual Account Account { get; set; } = null!;

    public virtual PersonalItem Item { get; set; } = null!;
}
