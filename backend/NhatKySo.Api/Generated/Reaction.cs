using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class Reaction
{
    public Guid ItemId { get; set; }

    public Guid AccountId { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public virtual Account Account { get; set; } = null!;

    public virtual PersonalItem Item { get; set; } = null!;
}
