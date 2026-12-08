using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class ItemImage
{
    public Guid ItemId { get; set; }

    public Guid MediaId { get; set; }

    public int Position { get; set; }

    public virtual PersonalItem Item { get; set; } = null!;

    public virtual MediaFile Media { get; set; } = null!;
}
