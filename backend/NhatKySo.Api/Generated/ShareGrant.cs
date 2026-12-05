using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class ShareGrant
{
    public Guid ItemId { get; set; }

    public Guid GroupId { get; set; }

    public string Permission { get; set; } = null!;

    public virtual ICollection<GrantRecipient> GrantRecipient { get; set; } = new List<GrantRecipient>();

    public virtual ShareGroup Group { get; set; } = null!;

    public virtual PersonalItem Item { get; set; } = null!;
}
