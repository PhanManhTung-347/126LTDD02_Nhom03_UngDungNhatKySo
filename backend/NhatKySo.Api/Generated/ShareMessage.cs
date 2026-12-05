using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class ShareMessage
{
    public Guid Id { get; set; }

    public Guid ItemId { get; set; }

    public Guid AuthorId { get; set; }

    public string Text { get; set; } = null!;

    public bool IsContribution { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public virtual Account Author { get; set; } = null!;

    public virtual PersonalItem Item { get; set; } = null!;
}
