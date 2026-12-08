using System.Globalization;
using System.Security.Claims;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public static class SharingService
{


    internal static IQueryable<Guid> VisibleIds(Store s, Guid reader) =>
        from item in s.Table<PersonalItem>()
        join recipient in s.Table<GrantRecipient>() on item.Id equals recipient.ItemId
        join member in s.Table<ShareMember>()
            on new { recipient.GroupId, recipient.AccountId } equals new { member.GroupId, member.AccountId }
        where recipient.AccountId == reader && !item.IsDeleted && (item.Kind == "DIARY" || item.Kind == "MOMENT")
        select item.Id;

    private static async Task<PersonalItem> OwnPublished(Store s, Guid id, Guid user, CancellationToken ct)
    {
        var item = await s.Table<PersonalItem>().SingleOrDefaultAsync(x =>
            x.Id == id && x.AccountId == user && !x.IsDeleted && (x.Kind == "DIARY" || x.Kind == "MOMENT"), ct);
        if (item is null || PersonalService.IsDraft(item)) throw Rule.Missing();
        return item;
    }

    private static async Task<ShareGroup> OwnGroup(Store s, Guid id, Guid user, CancellationToken ct) =>
        await s.Table<ShareGroup>().SingleOrDefaultAsync(x => x.Id == id && x.OwnerId == user, ct) ?? throw Rule.Missing();

    private static async Task<(PersonalItem Item, string Permission)> Access(Store s, Guid id, Guid user, CancellationToken ct)
    {
        var visible = VisibleIds(s, user);
        var item = await s.Table<PersonalItem>().AsNoTracking().SingleOrDefaultAsync(x => x.Id == id
            && !x.IsDeleted && (x.Kind == "DIARY" || x.Kind == "MOMENT")
            && (x.AccountId == user || visible.Contains(x.Id)), ct);
        if (item is null || PersonalService.IsDraft(item)) throw Rule.Missing();
        if (item.AccountId == user) return (item, "WRITE_TOGETHER");
        var permissions = await AllowedGrants(s, id, user).Select(x => x.Permission).ToListAsync(ct);
        if (permissions.Count == 0) throw Rule.Missing();
        return (item, Strongest(permissions));
    }

    private static IQueryable<ShareGrant> AllowedGrants(Store s, Guid id, Guid user) =>
        from grant in s.Table<ShareGrant>()
        join recipient in s.Table<GrantRecipient>()
            on new { grant.ItemId, grant.GroupId } equals new { recipient.ItemId, recipient.GroupId }
        join member in s.Table<ShareMember>()
            on new { recipient.GroupId, recipient.AccountId } equals new { member.GroupId, member.AccountId }
        where grant.ItemId == id && recipient.AccountId == user
        select grant;

    private static string Strongest(IEnumerable<string> permissions)
    {
        var set = permissions.ToHashSet();
        return set.Contains("WRITE_TOGETHER") ? "WRITE_TOGETHER" : set.Contains("INTERACT") ? "INTERACT" : "VIEW";
    }

    private static void Notify(Store s, Guid user, Guid actor, string kind, Guid? item = null, Guid? related = null)
    {
        if (user == actor) return;
        s.Table<Notification>().Add(new Notification
        {
            AccountId = user,
            ActorId = actor,
            Kind = kind,
            ItemId = item,
            RelatedId = related,
            CreatedAt = DateTimeOffset.UtcNow
        });
    }

    internal static async Task<IResult> NewGroup(GroupRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var owner = Rule.User(u);
        var group = new ShareGroup
        {
            Id = Guid.NewGuid(),
            OwnerId = owner,
            Name = Rule.Text(r.Name, "Tên nhóm", 40),
            Type = Rule.Choice(r.Type, "FAMILY", "FRIENDS", "PARTNER")
        };
        await s.Write(async () =>
        {
            if (await s.Table<ShareGroup>().CountAsync(x => x.OwnerId == owner, ct) >= 20)
                throw Rule.Conflict("Tối đa 20 nhóm.");
            s.Table<ShareGroup>().Add(group);
            return true;
        }, ct);
        return Results.Ok(new { group.Id });
    }

    internal static async Task<IResult> Invite(Guid id, InviteRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var owner = Rule.User(u);
        var email = Rule.Email(r.Email);
        var invitation = await s.Write(async () =>
        {
            await OwnGroup(s, id, owner, ct);
            if ((await s.Account(owner, ct)).Email == email) throw Rule.Bad("Bạn là chủ nhóm.");
            var target = await s.Table<Account>().SingleOrDefaultAsync(x => x.Email == email && x.Role == "USER", ct);
            if (target is not null && await s.Table<ShareMember>().AnyAsync(x => x.GroupId == id && x.AccountId == target.Id, ct))
                throw Rule.Conflict("Tài khoản đã ở trong nhóm.");
            var pending = await s.Table<Invitation>().Where(x => x.GroupId == id && x.Status == "PENDING").ToListAsync(ct);
            var found = pending.SingleOrDefault(x => x.Email == email);
            if (found is not null) return found.Id;
            if (pending.Count >= 100) throw Rule.Conflict("Nhóm đã đạt giới hạn lời mời đang chờ.");
            var row = new Invitation
            {
                Id = Guid.NewGuid(),
                GroupId = id,
                Email = email,
                Status = "PENDING",
                CreatedAt = DateTimeOffset.UtcNow
            };
            s.Table<Invitation>().Add(row);
            if (target is not null) Notify(s, target.Id, owner, "INVITATION", related: row.Id);
            return row.Id;
        }, ct);
        return Results.Ok(new { id = invitation });
    }

    internal static async Task<IResult> Reply(Guid id, ReplyRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var owner = Rule.User(u);
        await s.Write(async () =>
        {
            var email = (await s.Account(owner, ct)).Email;
            var invite = await s.Table<Invitation>().SingleOrDefaultAsync(x => x.Id == id && x.Email == email, ct)
                ?? throw Rule.Missing();
            var desired = r.Accept ? "ACCEPTED" : "DECLINED";
            if (invite.Status == desired) return true;
            if (invite.Status != "PENDING") throw Rule.Conflict("Lời mời đã được xử lý.");
            if (r.Accept)
            {
                if (await s.Table<ShareMember>().CountAsync(x => x.GroupId == invite.GroupId, ct) >= 100)
                    throw Rule.Conflict("Nhóm đã đầy.");
                if (!await s.Table<ShareMember>().AnyAsync(x => x.GroupId == invite.GroupId && x.AccountId == owner, ct))
                    s.Table<ShareMember>().Add(new ShareMember { GroupId = invite.GroupId, AccountId = owner, CreatedAt = DateTimeOffset.UtcNow });
            }
            invite.Status = desired;
            return true;
        }, ct);
        return Results.NoContent();
    }

    internal static async Task<IResult> Remove(Guid id, Guid member, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        await s.Write(async () =>
        {
            await OwnGroup(s, id, Rule.User(u), ct);
            await s.Table<GrantRecipient>().Where(x => x.GroupId == id && x.AccountId == member).ExecuteDeleteAsync(ct);
            await s.Table<ShareMember>().Where(x => x.GroupId == id && x.AccountId == member).ExecuteDeleteAsync(ct);
            return true;
        }, ct);
        return Results.NoContent();
    }

    internal static async Task<IResult> Grant(Guid id, GrantRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var owner = Rule.User(u);
        var permission = Rule.Choice(r.Permission, "VIEW", "INTERACT", "WRITE_TOGETHER");
        var groups = (r.GroupIds ?? []).Distinct().ToArray();
        if (groups.Length is < 1 or > 20) throw Rule.Bad("Chọn từ 1 đến 20 nhóm.");
        await s.Write(async () =>
        {
            var item = await OwnPublished(s, id, owner, ct);
            if (item.Kind == "MOMENT" && permission == "WRITE_TOGETHER")
                throw Rule.Bad("Chỉ nhật ký hỗ trợ viết cùng.");
            if (await s.Table<ShareGroup>().CountAsync(g => g.OwnerId == owner && groups.Contains(g.Id), ct) != groups.Length)
                throw Rule.Denied();
            var members = await s.Table<ShareMember>().Where(x => groups.Contains(x.GroupId)).ToListAsync(ct);
            var old = (await s.Table<GrantRecipient>().Where(x => x.ItemId == id)
                .Select(x => x.AccountId).ToListAsync(ct)).ToHashSet();
            await s.Table<ShareGrant>().Where(x => x.ItemId == id).ExecuteDeleteAsync(ct);
            s.Table<ShareGrant>().AddRange(groups.Select(g =>
                new ShareGrant { ItemId = id, GroupId = g, Permission = permission }));
            // Save principals before inserting dependent recipients, and remain inside the same transaction.
            await s.Db.SaveChangesAsync(ct);
            s.Table<GrantRecipient>().AddRange(members.Select(m =>
                new GrantRecipient { ItemId = id, GroupId = m.GroupId, AccountId = m.AccountId, CreatedAt = DateTimeOffset.UtcNow }));
            foreach (var account in members.Select(m => m.AccountId).Distinct().Where(account => !old.Contains(account)))
                Notify(s, account, owner, "SHARED", id);
            return true;
        }, ct);
        return Results.NoContent();
    }

    internal static async Task<IResult> Revoke(Guid id, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        await s.Write(async () =>
        {
            await OwnPublished(s, id, Rule.User(u), ct);
            await s.Table<ShareGrant>().Where(x => x.ItemId == id).ExecuteDeleteAsync(ct);
            return true;
        }, ct);
        return Results.NoContent();
    }

    internal static async Task<IResult> Heart(Guid id, HeartRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var user = Rule.User(u);
        await s.Write(async () =>
        {
            var (item, permission) = await Access(s, id, user, ct);
            if (permission == "VIEW") throw Rule.Denied();
            var old = await s.Table<Reaction>().SingleOrDefaultAsync(x => x.ItemId == id && x.AccountId == user, ct);
            if (r.Active && old is null)
            {
                s.Table<Reaction>().Add(new Reaction { ItemId = id, AccountId = user, CreatedAt = DateTimeOffset.UtcNow });
                Notify(s, item.AccountId, user, "HEART", id);
            }
            if (!r.Active && old is not null) s.Table<Reaction>().Remove(old);
            return true;
        }, ct);
        return Results.NoContent();
    }

    internal static async Task<IResult> Message(Guid id, MessageRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var user = Rule.User(u);
        var text = Rule.Text(r.Text, r.Contribution ? "Câu chuyện" : "Bình luận", r.Contribution ? 2000 : 500, multi: true);
        Rule.Id(r.MessageId);
        await s.Write(async () =>
        {
            var (item, permission) = await Access(s, id, user, ct);
            if (permission == "VIEW" || (r.Contribution && (item.Kind != "DIARY" || permission != "WRITE_TOGETHER")))
                throw Rule.Denied();
            var old = await s.Table<ShareMessage>().SingleOrDefaultAsync(x => x.Id == r.MessageId, ct);
            if (old is not null)
            {
                if (old.ItemId != id || old.AuthorId != user || old.Text != text || old.IsContribution != r.Contribution)
                    throw Rule.Conflict("ID nội dung đã được sử dụng.");
                return true;
            }
            s.Table<ShareMessage>().Add(new ShareMessage
            {
                Id = r.MessageId,
                ItemId = id,
                AuthorId = user,
                Text = text,
                IsContribution = r.Contribution,
                CreatedAt = DateTimeOffset.UtcNow
            });
            Notify(s, item.AccountId, user, r.Contribution ? "CONTRIBUTION" : "COMMENT", id);
            return true;
        }, ct);
        return Results.NoContent();
    }

    internal static async Task<IResult> Post(Guid id, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var user = Rule.User(u);
        var (item, _) = await Access(s, id, user, ct);
        return Results.Ok(await Project(s, item, user, true, ct));
    }

    private static async Task<object> Project(Store s, PersonalItem item, Guid reader, bool details, CancellationToken ct)
    {
        var refDto = new SharedRefDto(item.Kind, item.Id);
        var owner = await s.Account(item.AccountId, ct);
        var owns = item.AccountId == reader;
        var grantQuery = owns ? s.Table<ShareGrant>().Where(x => x.ItemId == item.Id) : AllowedGrants(s, item.Id, reader);
        var grants = await (from grant in grantQuery.AsNoTracking()
                            join grp in s.Table<ShareGroup>() on grant.GroupId equals grp.Id
                            select new { grant.GroupId, grant.Permission, grp.Name }).ToArrayAsync(ct);
        if (!owns && grants.Length == 0) throw Rule.Missing();
        var permission = Strongest(grants.Select(g => g.Permission));
        var data = Rule.Read(item.Payload);
        var images = await s.Table<ItemImage>().Where(p => p.ItemId == item.Id).OrderBy(p => p.Position)
            .Select(p => p.MediaId).ToListAsync(ct);
        var messages = details
            ? await (from m in s.Table<ShareMessage>().AsNoTracking()
                     join a in s.Table<Account>() on m.AuthorId equals a.Id
                     where m.ItemId == item.Id
                     orderby m.CreatedAt descending, m.Id descending
                     select new
                     {
                         @ref = refDto,
                         author = new PersonDto(a.Id, a.DisplayName, ""),
                         text = m.Text,
                         createdAt = m.CreatedAt,
                         contribution = m.IsContribution
                     }).Take(200).ToListAsync(ct)
            : null;
        var reactions = s.Table<Reaction>().Where(x => x.ItemId == item.Id);
        var groupIds = grants.Select(g => g.GroupId).ToArray();
        var recipientRows = owns ? await s.Table<GrantRecipient>().Where(x => x.ItemId == item.Id)
            .Select(x => new { x.GroupId, x.AccountId }).ToListAsync(ct) : null;
        return new
        {
            access = new
            {
                @ref = refDto,
                owner = new PersonDto(owner.Id, owner.DisplayName),
                groupIds,
                permission,
                recipientsByGroup = recipientRows?.GroupBy(g => g.GroupId)
                    .ToDictionary(g => g.Key, g => g.Select(x => x.AccountId).ToArray())
            },
            body = new
            {
                title = Rule.JsonText(data, "title", 120),
                body = Rule.JsonText(data, item.Kind == "DIARY" ? "content" : "note", 20000, false, true),
                createdAt = Rule.Ms(data, "createdAt"),
                mood = Rule.JsonText(data, "mood", 20, false),
                mediaIds = images
            },
            groupNames = grants.Select(g => g.Name).ToArray(),
            comments = messages?.Where(m => !m.contribution).Select(m => new {
                m.@ref,
                m.author,
                m.text,
                createdAt = m.createdAt.ToUnixTimeMilliseconds(),
                m.contribution
            }).ToArray(),
            contributions = messages?.Where(m => m.contribution).Select(m => new {
                m.@ref,
                m.author,
                m.text,
                createdAt = m.createdAt.ToUnixTimeMilliseconds(),
                m.contribution
            }).ToArray(),
            hearts = await reactions.CountAsync(ct),
            liked = await reactions.AnyAsync(x => x.AccountId == reader, ct)
        };
    }

    internal static async Task<IResult> State(int? limit, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var user = Rule.User(u);
        var account = await s.Account(user, ct);
        var max = Rule.Take(limit, 40);
        var groups = await (from g in s.Table<ShareGroup>().AsNoTracking()
                            join a in s.Table<Account>() on g.OwnerId equals a.Id
                            where g.OwnerId == user || s.Table<ShareMember>().Any(m => m.GroupId == g.Id && m.AccountId == user)
                            orderby g.Name
                            select new { g.Id, g.Name, g.Type, owner = new PersonDto(a.Id, a.DisplayName, "") }).Take(100).ToListAsync(ct);
        var ids = groups.Select(g => g.Id).ToArray();
        var members = await (from m in s.Table<ShareMember>()
                             join a in s.Table<Account>() on m.AccountId equals a.Id
                             where ids.Contains(m.GroupId)
                             select new { m.GroupId, person = new PersonDto(a.Id, a.DisplayName, "") }).ToListAsync(ct);
        var invitations = await (from i in s.Table<Invitation>()
                                 join g in s.Table<ShareGroup>() on i.GroupId equals g.Id
                                 join a in s.Table<Account>() on g.OwnerId equals a.Id
                                 where i.Email == account.Email && i.Status == "PENDING"
                                 orderby i.CreatedAt descending
                                 select new
                                 {
                                     invitation = new { i.Id, i.GroupId, i.Email },
                                     groupName = g.Name,
                                     @from = a.DisplayName
                                 }).Take(max).ToListAsync(ct);
        var pending = await (from i in s.Table<Invitation>()
                             join g in s.Table<ShareGroup>() on i.GroupId equals g.Id
                             where g.OwnerId == user && i.Status == "PENDING"
                             orderby i.CreatedAt descending
                             select new { i.Id, i.GroupId, i.Email }).Take(max).ToListAsync(ct);
        var active = s.Table<ShareGrant>();
        var personal = s.Table<PersonalItem>().AsNoTracking().Where(x => x.AccountId == user && !x.IsDeleted);
        async Task<List<object>> CardList(IQueryable<PersonalItem> query)
        {
            var cards = new List<object>();
            foreach (var item in await query.OrderByDescending(x => x.UpdatedAt).ThenBy(x => x.Id).Take(max).ToListAsync(ct))
            {
                if (PersonalService.IsDraft(item)) continue;
                try { cards.Add(await Project(s, item, user, false, ct)); }
                catch (ApiError error) when (error.Status == 404) { /* Grant was revoked during this read. */ }
            }
            return cards;
        }
        var visible = VisibleIds(s, user);
        var sent = await CardList(personal.Where(p => active.Any(g => g.ItemId == p.Id)));
        var received = await CardList(s.Table<PersonalItem>().AsNoTracking().Where(p => visible.Contains(p.Id)));
        var archived = await CardList(personal.Where(p => !active.Any(g => g.ItemId == p.Id)
            && (s.Table<ShareMessage>().Any(m => m.ItemId == p.Id) || s.Table<Reaction>().Any(m => m.ItemId == p.Id))));
        return Results.Ok(new
        {
            groups = groups.Select(g => new {
                g.Id,
                g.Name,
                g.Type,
                g.owner,
                members = members.Where(m => m.GroupId == g.Id).Select(m => m.person)
            }),
            invitations,
            pending,
            sent,
            received,
            archived,
            notifications = await Notices(s, user, null, max, ct)
        });
    }

    internal static async Task<IResult> Notifications(long? before, int? limit, ClaimsPrincipal u, Store s, CancellationToken ct) =>
        Results.Ok(await Notices(s, Rule.User(u), before, Rule.Take(limit), ct));

    private static async Task<IReadOnlyList<object>> Notices(Store s, Guid user, long? before, int limit, CancellationToken ct)
    {
        var visible = VisibleIds(s, user);
        var rows = await (from n in s.Table<Notification>().AsNoTracking()
                          join a in s.Table<Account>() on n.ActorId equals a.Id
                          where n.AccountId == user && (before == null || n.Id < before)
                          orderby n.Id descending
                          select new
                          {
                              n.Id,
                              n.Kind,
                              actorName = a.DisplayName,
                              n.CreatedAt,
                              n.ReadAt,
                              n.RelatedId,
                              item = s.Table<PersonalItem>().Where(x => x.Id == n.ItemId && !x.IsDeleted
                                  && (x.AccountId == user || visible.Contains(x.Id))).Select(x =>
                                    new SharedRefDto(x.Kind, x.Id)).FirstOrDefault()
                          }).Take(limit).ToListAsync(ct);
        return rows.Select(x => (object)new
        {
            id = x.Id.ToString(CultureInfo.InvariantCulture),
            x.Kind,
            x.actorName,
            createdAt = x.CreatedAt.ToUnixTimeMilliseconds(),
            @ref = x.item,
            x.RelatedId,
            subject = "",
            unread = x.ReadAt is null
        }).ToArray();
    }

    internal static async Task<IResult> Read(MarkReadRequest r, ClaimsPrincipal u, Store s, CancellationToken ct)
    {
        var ids = r.Ids ?? [];
        if (ids.Length > 100 || ids.Any(id => id <= 0)) throw Rule.Bad("Danh sách thông báo không hợp lệ.");
        var user = Rule.User(u);
        var now = DateTimeOffset.UtcNow;
        await s.Table<Notification>().Where(x => x.AccountId == user && ids.Contains(x.Id) && x.ReadAt == null)
            .ExecuteUpdateAsync(update => update.SetProperty(x => x.ReadAt, now), ct);
        return Results.NoContent();
    }
}
