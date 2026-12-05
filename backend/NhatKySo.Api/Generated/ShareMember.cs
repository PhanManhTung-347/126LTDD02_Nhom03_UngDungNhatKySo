using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class ShareMember
{
    public Guid GroupId { get; set; }

    public Guid AccountId { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public virtual Account Account { get; set; } = null!;

    public virtual ShareGroup Group { get; set; } = null!;
}
