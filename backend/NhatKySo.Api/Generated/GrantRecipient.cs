using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class GrantRecipient
{
    public Guid ItemId { get; set; }

    public Guid GroupId { get; set; }

    public Guid AccountId { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public virtual Account Account { get; set; } = null!;

    public virtual ShareGrant ShareGrant { get; set; } = null!;
}
