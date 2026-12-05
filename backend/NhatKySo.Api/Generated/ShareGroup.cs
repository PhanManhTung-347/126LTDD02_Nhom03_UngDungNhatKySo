using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class ShareGroup
{
    public Guid Id { get; set; }

    public Guid OwnerId { get; set; }

    public string Name { get; set; } = null!;

    public string Type { get; set; } = null!;

    public virtual ICollection<Invitation> Invitation { get; set; } = new List<Invitation>();

    public virtual Account Owner { get; set; } = null!;

    public virtual ICollection<ShareGrant> ShareGrant { get; set; } = new List<ShareGrant>();

    public virtual ICollection<ShareMember> ShareMember { get; set; } = new List<ShareMember>();
}
