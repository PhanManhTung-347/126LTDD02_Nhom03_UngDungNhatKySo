using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class PersonalItem
{
    public Guid Id { get; set; }

    public Guid AccountId { get; set; }

    public string Kind { get; set; } = null!;

    public DateOnly? LocalDay { get; set; }

    public string Payload { get; set; } = null!;

    public bool IsDeleted { get; set; }

    public long Version { get; set; }

    public DateTimeOffset UpdatedAt { get; set; }

    public virtual Account Account { get; set; } = null!;

    public virtual ICollection<ItemImage> ItemImage { get; set; } = new List<ItemImage>();

    public virtual ICollection<Notification> Notification { get; set; } = new List<Notification>();

    public virtual ICollection<Reaction> Reaction { get; set; } = new List<Reaction>();

    public virtual ICollection<ShareGrant> ShareGrant { get; set; } = new List<ShareGrant>();

    public virtual ICollection<ShareMessage> ShareMessage { get; set; } = new List<ShareMessage>();

    public virtual ICollection<SyncOperation> SyncOperation { get; set; } = new List<SyncOperation>();
}
