using System;
using System.Collections.Generic;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public partial class NhatKySoContext : DbContext
{
    public NhatKySoContext(DbContextOptions<NhatKySoContext> options)
        : base(options)
    {
    }

    public virtual DbSet<Account> Account { get; set; }

    public virtual DbSet<AuditEvent> AuditEvent { get; set; }

    public virtual DbSet<AuthChallenge> AuthChallenge { get; set; }

    public virtual DbSet<BackupPolicy> BackupPolicy { get; set; }

    public virtual DbSet<BackupVersion> BackupVersion { get; set; }

    public virtual DbSet<DeviceSession> DeviceSession { get; set; }

    public virtual DbSet<GrantRecipient> GrantRecipient { get; set; }

    public virtual DbSet<Invitation> Invitation { get; set; }

    public virtual DbSet<ItemImage> ItemImage { get; set; }

    public virtual DbSet<MediaFile> MediaFile { get; set; }

    public virtual DbSet<Notification> Notification { get; set; }

    public virtual DbSet<PersonalItem> PersonalItem { get; set; }

    public virtual DbSet<Reaction> Reaction { get; set; }

    public virtual DbSet<ShareGrant> ShareGrant { get; set; }

    public virtual DbSet<ShareGroup> ShareGroup { get; set; }

    public virtual DbSet<ShareMember> ShareMember { get; set; }

    public virtual DbSet<ShareMessage> ShareMessage { get; set; }

    public virtual DbSet<SyncOperation> SyncOperation { get; set; }

    protected override void OnModelCreating(ModelBuilder modelBuilder)
    {
        modelBuilder.Entity<Account>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__Account__3214EC07D8FA7802");

            entity.HasIndex(e => e.Email, "UQ__Account__A9D105345FA3B9E8").IsUnique();

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.DisplayName).HasMaxLength(80);
            entity.Property(e => e.Email).HasMaxLength(254);
            entity.Property(e => e.PasswordHash).HasMaxLength(512);
            entity.Property(e => e.Role)
                .HasMaxLength(5)
                .IsUnicode(false);
        });

        modelBuilder.Entity<AuditEvent>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__AuditEve__3214EC07B236642D");

            entity.HasIndex(e => new { e.CreatedAt, e.Id }, "IX_AuditEvent_Created").IsDescending();

            entity.Property(e => e.Action)
                .HasMaxLength(40)
                .IsUnicode(false);
            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.Target).HasMaxLength(150);

            entity.HasOne(d => d.Actor).WithMany(p => p.AuditEvent)
                .HasForeignKey(d => d.ActorId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__AuditEven__Actor__07C12930");
        });

        modelBuilder.Entity<AuthChallenge>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__AuthChal__3214EC0758FD40B8");

            entity.HasIndex(e => new { e.AccountId, e.Purpose, e.Closed }, "IX_AuthChallenge_Account");

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.Digest)
                .HasMaxLength(64)
                .IsUnicode(false);
            entity.Property(e => e.ExpiresAt).HasPrecision(0);
            entity.Property(e => e.Purpose)
                .HasMaxLength(12)
                .IsUnicode(false);

            entity.HasOne(d => d.Account).WithMany(p => p.AuthChallenge)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__AuthChall__Accou__403A8C7D");
        });

        modelBuilder.Entity<BackupPolicy>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__BackupPo__3214EC07B244D16C");

            entity.Property(e => e.Id).ValueGeneratedNever();
        });

        modelBuilder.Entity<BackupVersion>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__BackupVe__3214EC07E189C7EE");

            entity.HasIndex(e => new { e.AccountId, e.CreatedAt }, "IX_BackupVersion_Account").IsDescending(false, true);

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.Error).HasMaxLength(300);
            entity.Property(e => e.Status)
                .HasMaxLength(8)
                .IsUnicode(false);

            entity.HasOne(d => d.Account).WithMany(p => p.BackupVersion)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__BackupVer__Accou__02084FDA");
        });

        modelBuilder.Entity<DeviceSession>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__DeviceSe__3214EC077A5C6ABA");

            entity.HasIndex(e => new { e.AccountId, e.RevokedAt }, "IX_DeviceSession_Account");

            entity.HasIndex(e => e.TokenHash, "UQ__DeviceSe__BCB33F9252FA32D2").IsUnique();

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.DeviceName).HasMaxLength(100);
            entity.Property(e => e.ExpiresAt).HasPrecision(0);
            entity.Property(e => e.RevokedAt).HasPrecision(0);
            entity.Property(e => e.SeenAt).HasPrecision(0);
            entity.Property(e => e.TokenHash)
                .HasMaxLength(64)
                .IsUnicode(false);

            entity.HasOne(d => d.Account).WithMany(p => p.DeviceSession)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__DeviceSes__Accou__3D5E1FD2");
        });

        modelBuilder.Entity<GrantRecipient>(entity =>
        {
            entity.HasKey(e => new { e.ItemId, e.GroupId, e.AccountId }).HasName("PK__GrantRec__6403B1184B8A0772");

            entity.HasIndex(e => new { e.AccountId, e.ItemId }, "IX_GrantRecipient_Account");

            entity.Property(e => e.CreatedAt).HasPrecision(0);

            entity.HasOne(d => d.Account).WithMany(p => p.GrantRecipient)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__GrantReci__Accou__6A30C649");

            entity.HasOne(d => d.ShareGrant).WithMany(p => p.GrantRecipient)
                .HasForeignKey(d => new { d.ItemId, d.GroupId })
                .HasConstraintName("FK__GrantRecipient__6B24EA82");
        });

        modelBuilder.Entity<Invitation>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__Invitati__3214EC07A08D16FB");

            entity.HasIndex(e => new { e.Email, e.Status }, "IX_Invitation_Email");

            entity.HasIndex(e => new { e.GroupId, e.Email }, "UX_Invitation_Pending")
                .IsUnique()
                .HasFilter("([Status]='PENDING')");

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.Email).HasMaxLength(254);
            entity.Property(e => e.Status)
                .HasMaxLength(8)
                .IsUnicode(false);

            entity.HasOne(d => d.Group).WithMany(p => p.Invitation)
                .HasForeignKey(d => d.GroupId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__Invitatio__Group__619B8048");
        });

        modelBuilder.Entity<ItemImage>(entity =>
        {
            entity.HasKey(e => new { e.ItemId, e.MediaId }).HasName("PK__ItemImag__9952A8D72F4230EC");

            entity.HasIndex(e => new { e.ItemId, e.Position }, "UQ__ItemImag__F7D636010F768C5D").IsUnique();

            entity.HasOne(d => d.Item).WithMany(p => p.ItemImage)
                .HasForeignKey(d => d.ItemId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ItemImage__ItemI__5441852A");

            entity.HasOne(d => d.Media).WithMany(p => p.ItemImage)
                .HasForeignKey(d => d.MediaId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ItemImage__Media__5535A963");
        });

        modelBuilder.Entity<MediaFile>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__MediaFil__3214EC07A334B36A");

            entity.HasIndex(e => e.OwnerId, "IX_MediaFile_Owner");

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.ContentType)
                .HasMaxLength(24)
                .IsUnicode(false);
            entity.Property(e => e.CreatedAt).HasPrecision(0);

            entity.HasOne(d => d.Owner).WithMany(p => p.MediaFile)
                .HasForeignKey(d => d.OwnerId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__MediaFile__Owner__4E88ABD4");
        });

        modelBuilder.Entity<Notification>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__Notifica__3214EC076EFCDB31");

            entity.HasIndex(e => new { e.AccountId, e.Id }, "IX_Notification_Account").IsDescending(false, true);

            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.Kind)
                .HasMaxLength(12)
                .IsUnicode(false);
            entity.Property(e => e.ReadAt).HasPrecision(0);

            entity.HasOne(d => d.Account).WithMany(p => p.NotificationAccount)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__Notificat__Accou__75A278F5");

            entity.HasOne(d => d.Actor).WithMany(p => p.NotificationActor)
                .HasForeignKey(d => d.ActorId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__Notificat__Actor__76969D2E");

            entity.HasOne(d => d.Item).WithMany(p => p.Notification)
                .HasForeignKey(d => d.ItemId)
                .HasConstraintName("FK__Notificat__ItemI__778AC167");
        });

        modelBuilder.Entity<PersonalItem>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__Personal__3214EC07B26E97FE");

            entity.HasIndex(e => new { e.AccountId, e.Kind, e.IsDeleted }, "IX_Item_AccountKind");

            entity.HasIndex(e => new { e.AccountId, e.LocalDay }, "UX_Item_DiaryDay")
                .IsUnique()
                .HasFilter("([Kind]='DIARY' AND [IsDeleted]=(0))");

            entity.HasIndex(e => new { e.AccountId, e.Version }, "UX_Item_OwnerVersion").IsUnique();

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.Kind)
                .HasMaxLength(10)
                .IsUnicode(false);
            entity.Property(e => e.UpdatedAt).HasPrecision(0);

            entity.HasOne(d => d.Account).WithMany(p => p.PersonalItem)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__PersonalI__Accou__440B1D61");
        });

        modelBuilder.Entity<Reaction>(entity =>
        {
            entity.HasKey(e => new { e.ItemId, e.AccountId }).HasName("PK__Reaction__013759D14FEC6287");

            entity.Property(e => e.CreatedAt).HasPrecision(0);

            entity.HasOne(d => d.Account).WithMany(p => p.Reaction)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__Reaction__Accoun__6EF57B66");

            entity.HasOne(d => d.Item).WithMany(p => p.Reaction)
                .HasForeignKey(d => d.ItemId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__Reaction__ItemId__6E01572D");
        });

        modelBuilder.Entity<ShareGrant>(entity =>
        {
            entity.HasKey(e => new { e.ItemId, e.GroupId }).HasName("PK__ShareGra__C3372CBD1F298A92");

            entity.Property(e => e.Permission)
                .HasMaxLength(14)
                .IsUnicode(false);

            entity.HasOne(d => d.Group).WithMany(p => p.ShareGrant)
                .HasForeignKey(d => d.GroupId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareGran__Group__66603565");

            entity.HasOne(d => d.Item).WithMany(p => p.ShareGrant)
                .HasForeignKey(d => d.ItemId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareGran__ItemI__656C112C");
        });

        modelBuilder.Entity<ShareGroup>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__ShareGro__3214EC074DB09F76");

            entity.HasIndex(e => new { e.OwnerId, e.Name }, "UQ__ShareGro__E6A4DDF6078894A5").IsUnique();

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.Name).HasMaxLength(40);
            entity.Property(e => e.Type)
                .HasMaxLength(8)
                .IsUnicode(false);

            entity.HasOne(d => d.Owner).WithMany(p => p.ShareGroup)
                .HasForeignKey(d => d.OwnerId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareGrou__Owner__59FA5E80");
        });

        modelBuilder.Entity<ShareMember>(entity =>
        {
            entity.HasKey(e => new { e.GroupId, e.AccountId }).HasName("PK__ShareMem__67D32930AC9CA051");

            entity.Property(e => e.CreatedAt).HasPrecision(0);

            entity.HasOne(d => d.Account).WithMany(p => p.ShareMember)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareMemb__Accou__5EBF139D");

            entity.HasOne(d => d.Group).WithMany(p => p.ShareMember)
                .HasForeignKey(d => d.GroupId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareMemb__Group__5DCAEF64");
        });

        modelBuilder.Entity<ShareMessage>(entity =>
        {
            entity.HasKey(e => e.Id).HasName("PK__ShareMes__3214EC075F6D2301");

            entity.HasIndex(e => new { e.ItemId, e.CreatedAt }, "IX_Message_Item");

            entity.Property(e => e.Id).ValueGeneratedNever();
            entity.Property(e => e.CreatedAt).HasPrecision(0);
            entity.Property(e => e.Text).HasMaxLength(2000);

            entity.HasOne(d => d.Author).WithMany(p => p.ShareMessage)
                .HasForeignKey(d => d.AuthorId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareMess__Autho__72C60C4A");

            entity.HasOne(d => d.Item).WithMany(p => p.ShareMessage)
                .HasForeignKey(d => d.ItemId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__ShareMess__ItemI__71D1E811");
        });

        modelBuilder.Entity<SyncOperation>(entity =>
        {
            entity.HasKey(e => new { e.AccountId, e.Id }).HasName("PK__SyncOper__57BCEB66E2D008C0");

            entity.Property(e => e.RequestHash)
                .HasMaxLength(64)
                .IsUnicode(false);

            entity.HasOne(d => d.Account).WithMany(p => p.SyncOperation)
                .HasForeignKey(d => d.AccountId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__SyncOpera__Accou__4AB81AF0");

            entity.HasOne(d => d.Item).WithMany(p => p.SyncOperation)
                .HasForeignKey(d => d.ItemId)
                .OnDelete(DeleteBehavior.ClientSetNull)
                .HasConstraintName("FK__SyncOpera__ItemI__4BAC3F29");
        });

        OnModelCreatingPartial(modelBuilder);
    }

    partial void OnModelCreatingPartial(ModelBuilder modelBuilder);
}
