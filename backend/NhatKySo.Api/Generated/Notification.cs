using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class Notification
{
    public long Id { get; set; }

    public Guid AccountId { get; set; }

    public Guid ActorId { get; set; }

    public Guid? ItemId { get; set; }

    public Guid? RelatedId { get; set; }

    public string Kind { get; set; } = null!;

    public DateTimeOffset CreatedAt { get; set; }

    public DateTimeOffset? ReadAt { get; set; }

    public virtual Account Account { get; set; } = null!;

    public virtual Account Actor { get; set; } = null!;

    public virtual PersonalItem? Item { get; set; }
}
