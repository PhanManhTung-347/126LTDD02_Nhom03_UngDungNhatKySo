-- Chạy toàn bộ bằng SSMS trên instance trống. Không chạy lại trên database đã khởi tạo.
USE master;
GO
IF DB_ID(N'NhatKySo') IS NULL CREATE DATABASE NhatKySo;
GO
USE NhatKySo;
GO
SET XACT_ABORT ON;
BEGIN TRANSACTION;

CREATE TABLE dbo.Account (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    Email nvarchar(254) NOT NULL UNIQUE,
    DisplayName nvarchar(80) NOT NULL,
    PasswordHash nvarchar(512) NOT NULL,
    [Role] varchar(5) NOT NULL CHECK ([Role] IN ('USER','ADMIN')),
    Verified bit NOT NULL,
    Locked bit NOT NULL,
    CreatedAt datetimeoffset(0) NOT NULL,
    SyncVersion bigint NOT NULL CHECK (SyncVersion >= 0)
);
CREATE TABLE dbo.DeviceSession (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    DeviceName nvarchar(100) NOT NULL,
    TokenHash varchar(64) NOT NULL UNIQUE,
    CreatedAt datetimeoffset(0) NOT NULL,
    SeenAt datetimeoffset(0) NOT NULL,
    ExpiresAt datetimeoffset(0) NOT NULL,
    RevokedAt datetimeoffset(0) NULL
);
CREATE INDEX IX_DeviceSession_Account ON dbo.DeviceSession(AccountId, RevokedAt);
CREATE TABLE dbo.AuthChallenge (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    Purpose varchar(12) NOT NULL CHECK (Purpose IN ('VERIFY','RESET','ADMIN')),
    Digest varchar(64) NOT NULL,
    ExpiresAt datetimeoffset(0) NOT NULL,
    Attempts int NOT NULL,
    Closed bit NOT NULL
);
CREATE INDEX IX_AuthChallenge_Account ON dbo.AuthChallenge(AccountId, Purpose, Closed);
CREATE TABLE dbo.PersonalItem (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    Kind varchar(10) NOT NULL CHECK (Kind IN ('DIARY','MOMENT','ACTIVITY','CATEGORY','GPS','PROFILE')),
    LocalDay date NULL,
    Payload nvarchar(max) NOT NULL CHECK (ISJSON(Payload)=1),
    IsDeleted bit NOT NULL,
    [Version] bigint NOT NULL CHECK ([Version] > 0),
    UpdatedAt datetimeoffset(0) NOT NULL,
    CONSTRAINT CK_PersonalItem_DiaryDay CHECK ((Kind='DIARY' AND LocalDay IS NOT NULL) OR (Kind<>'DIARY' AND LocalDay IS NULL))
);
CREATE UNIQUE INDEX UX_Item_OwnerVersion ON dbo.PersonalItem(AccountId, [Version]);
CREATE UNIQUE INDEX UX_Item_DiaryDay ON dbo.PersonalItem(AccountId, LocalDay)
    WHERE Kind='DIARY' AND IsDeleted=0;
CREATE INDEX IX_Item_AccountKind ON dbo.PersonalItem(AccountId, Kind, IsDeleted);

CREATE TABLE dbo.SyncOperation (
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    Id uniqueidentifier NOT NULL,
    RequestHash varchar(64) NOT NULL,
    ItemId uniqueidentifier NOT NULL REFERENCES dbo.PersonalItem(Id),
    AppliedVersion bigint NOT NULL,
    PRIMARY KEY(AccountId, Id)
);
CREATE TABLE dbo.MediaFile (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    OwnerId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    ContentType varchar(24) NOT NULL,
    Bytes varbinary(max) NOT NULL CHECK(DATALENGTH(Bytes) BETWEEN 1 AND 5242880),
    ByteCount int NOT NULL CHECK(ByteCount BETWEEN 1 AND 5242880),
    CreatedAt datetimeoffset(0) NOT NULL
);
CREATE INDEX IX_MediaFile_Owner ON dbo.MediaFile(OwnerId);
CREATE TABLE dbo.ItemImage (
    ItemId uniqueidentifier NOT NULL REFERENCES dbo.PersonalItem(Id),
    MediaId uniqueidentifier NOT NULL REFERENCES dbo.MediaFile(Id),
    Position int NOT NULL CHECK (Position BETWEEN 0 AND 9),
    PRIMARY KEY(ItemId, MediaId),
    UNIQUE(ItemId, Position)
);

CREATE TABLE dbo.ShareGroup (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    OwnerId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    [Name] nvarchar(40) NOT NULL,
    [Type] varchar(8) NOT NULL CHECK ([Type] IN ('FAMILY','FRIENDS','PARTNER')),
    UNIQUE(OwnerId, [Name])
);
CREATE TABLE dbo.ShareMember (
    GroupId uniqueidentifier NOT NULL REFERENCES dbo.ShareGroup(Id),
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    CreatedAt datetimeoffset(0) NOT NULL,
    PRIMARY KEY(GroupId, AccountId)
);
CREATE TABLE dbo.Invitation (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    GroupId uniqueidentifier NOT NULL REFERENCES dbo.ShareGroup(Id),
    Email nvarchar(254) NOT NULL,
    [Status] varchar(8) NOT NULL CHECK ([Status] IN ('PENDING','ACCEPTED','DECLINED')),
    CreatedAt datetimeoffset(0) NOT NULL
);
CREATE UNIQUE INDEX UX_Invitation_Pending ON dbo.Invitation(GroupId, Email) WHERE [Status]='PENDING';
CREATE INDEX IX_Invitation_Email ON dbo.Invitation(Email, [Status]);
CREATE TABLE dbo.ShareGrant (
    ItemId uniqueidentifier NOT NULL REFERENCES dbo.PersonalItem(Id),
    GroupId uniqueidentifier NOT NULL REFERENCES dbo.ShareGroup(Id),
    [Permission] varchar(14) NOT NULL CHECK ([Permission] IN ('VIEW','INTERACT','WRITE_TOGETHER')),
    PRIMARY KEY(ItemId, GroupId)
);
-- Ảnh chụp danh sách người nhận tại lúc chia sẻ, để người vào nhóm sau không thấy bài cũ.
CREATE TABLE dbo.GrantRecipient (
    ItemId uniqueidentifier NOT NULL,
    GroupId uniqueidentifier NOT NULL,
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    CreatedAt datetimeoffset(0) NOT NULL,
    PRIMARY KEY(ItemId, GroupId, AccountId),
    FOREIGN KEY (ItemId, GroupId) REFERENCES dbo.ShareGrant(ItemId, GroupId) ON DELETE CASCADE
);
CREATE INDEX IX_GrantRecipient_Account ON dbo.GrantRecipient(AccountId, ItemId);
CREATE TABLE dbo.Reaction (
    ItemId uniqueidentifier NOT NULL REFERENCES dbo.PersonalItem(Id),
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    CreatedAt datetimeoffset(0) NOT NULL,
    PRIMARY KEY(ItemId, AccountId)
);
CREATE TABLE dbo.ShareMessage (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    ItemId uniqueidentifier NOT NULL REFERENCES dbo.PersonalItem(Id),
    AuthorId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    [Text] nvarchar(2000) NOT NULL,
    IsContribution bit NOT NULL,
    CreatedAt datetimeoffset(0) NOT NULL
);
CREATE INDEX IX_Message_Item ON dbo.ShareMessage(ItemId, CreatedAt);
CREATE TABLE dbo.Notification (
    Id bigint IDENTITY PRIMARY KEY,
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    ActorId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    ItemId uniqueidentifier NULL REFERENCES dbo.PersonalItem(Id),
    RelatedId uniqueidentifier NULL,
    Kind varchar(12) NOT NULL CHECK(Kind IN ('INVITATION','SHARED','HEART','COMMENT','CONTRIBUTION','BACKUP','QUOTA')),
    CreatedAt datetimeoffset(0) NOT NULL,
    ReadAt datetimeoffset(0) NULL
);
CREATE INDEX IX_Notification_Account ON dbo.Notification(AccountId, Id DESC);

CREATE TABLE dbo.BackupPolicy (
    Id int NOT NULL PRIMARY KEY CHECK(Id=1),
    QuotaMb int NOT NULL CHECK(QuotaMb BETWEEN 10 AND 500),
    MaxVersions int NOT NULL CHECK(MaxVersions BETWEEN 2 AND 10),
    RetentionDays int NOT NULL CHECK(RetentionDays BETWEEN 7 AND 365),
    WarningPercent int NOT NULL CHECK(WarningPercent BETWEEN 50 AND 95)
);
INSERT dbo.BackupPolicy(Id, QuotaMb, MaxVersions, RetentionDays, WarningPercent) VALUES (1,100,5,90,80);
CREATE TABLE dbo.BackupVersion (
    Id uniqueidentifier NOT NULL PRIMARY KEY,
    AccountId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    [Status] varchar(8) NOT NULL CHECK([Status] IN ('READY','FAILED')),
    ByteCount int NOT NULL CHECK(ByteCount >= 0),
    Snapshot nvarchar(max) NULL CHECK(Snapshot IS NULL OR ISJSON(Snapshot)=1),
    Error nvarchar(300) NULL,
    CreatedAt datetimeoffset(0) NOT NULL
);
CREATE INDEX IX_BackupVersion_Account ON dbo.BackupVersion(AccountId, CreatedAt DESC);
CREATE TABLE dbo.AuditEvent (
    Id bigint IDENTITY PRIMARY KEY,
    ActorId uniqueidentifier NOT NULL REFERENCES dbo.Account(Id),
    [Action] varchar(40) NOT NULL,
    Target nvarchar(150) NOT NULL,
    CreatedAt datetimeoffset(0) NOT NULL
);
CREATE INDEX IX_AuditEvent_Created ON dbo.AuditEvent(CreatedAt DESC, Id DESC);
COMMIT;
GO
ALTER TABLE dbo.Account
ADD GoogleSubject nvarchar(255) NULL;
GO
CREATE UNIQUE INDEX UX_Account_GoogleSubject
ON dbo.Account (GoogleSubject)
WHERE GoogleSubject IS NOT NULL;