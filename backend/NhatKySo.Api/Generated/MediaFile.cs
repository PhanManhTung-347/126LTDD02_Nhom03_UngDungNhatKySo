using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class MediaFile
{
    public Guid Id { get; set; }

    public Guid OwnerId { get; set; }

    public string ContentType { get; set; } = null!;

    public byte[] Bytes { get; set; } = null!;

    public int ByteCount { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public virtual ICollection<ItemImage> ItemImage { get; set; } = new List<ItemImage>();

    public virtual Account Owner { get; set; } = null!;
}
