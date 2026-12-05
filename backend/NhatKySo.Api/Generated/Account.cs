using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class Account
{
    public Guid Id { get; set; }

    public string Email { get; set; } = null!;

    public string DisplayName { get; set; } = null!;

    public string PasswordHash { get; set; } = null!;

    public string Role { get; set; } = null!;

    public bool Verified { get; set; }

    public bool Locked { get; set; }

    public DateTimeOffset CreatedAt { get; set; }

    public long SyncVersion { get; set; }
    public string? GoogleSubject { get; set; }

    public virtual ICollection<AuditEvent> AuditEvent { get; set; } = new List<AuditEvent>();

    public virtual ICollection<AuthChallenge> AuthChallenge { get; set; } = new List<AuthChallenge>();

    public virtual ICollection<BackupVersion> BackupVersion { get; set; } = new List<BackupVersion>();

    public virtual ICollection<DeviceSession> DeviceSession { get; set; } = new List<DeviceSession>();

    public virtual ICollection<GrantRecipient> GrantRecipient { get; set; } = new List<GrantRecipient>();

    public virtual ICollection<MediaFile> MediaFile { get; set; } = new List<MediaFile>();

    public virtual ICollection<Notification> NotificationAccount { get; set; } = new List<Notification>();

    public virtual ICollection<Notification> NotificationActor { get; set; } = new List<Notification>();

    public virtual ICollection<PersonalItem> PersonalItem { get; set; } = new List<PersonalItem>();

    public virtual ICollection<Reaction> Reaction { get; set; } = new List<Reaction>();

    public virtual ICollection<ShareGroup> ShareGroup { get; set; } = new List<ShareGroup>();

    public virtual ICollection<ShareMember> ShareMember { get; set; } = new List<ShareMember>();

    public virtual ICollection<ShareMessage> ShareMessage { get; set; } = new List<ShareMessage>();

    public virtual ICollection<SyncOperation> SyncOperation { get; set; } = new List<SyncOperation>();
}
