using System.Net;
using System.Net.Http.Json;
using System.Security.Claims;
using System.Text.Json;
using System.Text.RegularExpressions;
using Microsoft.EntityFrameworkCore;

namespace NhatKySo.Api;

public static class AiService
{
    private static readonly Regex PrivateText = new(
        @"[A-Z0-9._%+\-]+@[A-Z0-9.\-]+\.[A-Z]{2,}|(?:\+84|0)(?:[ .-]*[0-9]){9}",
        RegexOptions.IgnoreCase | RegexOptions.CultureInvariant | RegexOptions.NonBacktracking);



    private static string Snippet(string? input, int limit)
    {
        var clean = PrivateText.Replace(input ?? "", "[ẩn thông tin liên hệ]");
        if (clean.Length <= limit) return clean;
        var cut = char.IsHighSurrogate(clean[limit - 1]) ? limit - 1 : limit;
        return clean[..cut];
    }

    internal static async Task<object> Prepare(AiRequest r, Guid owner, Store s, CancellationToken ct)
    {
        var task = Rule.Choice(r.Task, "DRAFT", "POLISH", "TITLES", "QUESTIONS", "WEEK", "CAPTION");
        var items = s.Table<PersonalItem>().AsNoTracking().Where(x => x.AccountId == owner && !x.IsDeleted);
        if (task == "WEEK")
        {
            if (r.SourceId is not null) throw Rule.Bad("Nhìn lại tuần dùng khoảng ngày.");
            var from = r.FromDay ?? throw Rule.Bad("Thiếu ngày bắt đầu.");
            var to = r.ToDay ?? throw Rule.Bad("Thiếu ngày kết thúc.");
            if (to.DayNumber - from.DayNumber is < 0 or > 6) throw Rule.Bad("Chọn khoảng từ 1 đến 7 ngày.");
            var rows = await items.Where(x => x.Kind == "DIARY" && x.LocalDay >= from && x.LocalDay <= to)
                .OrderBy(x => x.LocalDay).ToListAsync(ct);
            var notes = rows.Where(x => !PersonalService.IsDraft(x)).Select(x =>
            {
                var data = Rule.Read(x.Payload);
                return new
                {
                    day = x.LocalDay,
                    title = Snippet(Rule.JsonText(data, "title", 120), 120),
                    excerpt = Snippet(Rule.JsonText(data, "content", 20000, false, true), 300),
                    mood = Rule.JsonText(data, "mood", 20, false)
                };
            }).ToArray();
            if (notes.Length == 0) throw new ApiError(422, "no_source", "Khoảng ngày này chưa có nhật ký đã lưu.");
            return new { task, fromDay = from, toDay = to, diaryCount = notes.Length, notes };
        }

        var inputTitle = Rule.Text(r.Title, "Tiêu đề", 120, false);
        var inputBody = Rule.Text(r.Body, "Nội dung", 20000, false, true);
        var mood = "";
        if (r.SourceId is { } source)
        {
            var kind = task == "CAPTION" ? "MOMENT" : "DIARY";
            var item = await items.SingleOrDefaultAsync(x => x.Id == source && x.Kind == kind, ct)
                ?? throw Rule.Missing();
            var d = Rule.Read(item.Payload);
            if (r.Title is null) inputTitle = Rule.JsonText(d, "title", 120);
            if (r.Body is null) inputBody = Rule.JsonText(d, kind == "DIARY" ? "content" : "note", 20000, false, true);
            mood = Rule.JsonText(d, "mood", 20, false);
        }
        if (inputTitle.Length == 0 && inputBody.Length == 0)
            throw new ApiError(422, "no_source", "Nhập nội dung hoặc chọn một bản ghi của bạn.");
        if (task == "POLISH" && inputBody.Length == 0) throw Rule.Bad("Hãy nhập đoạn văn cần chỉnh.");
        return new
        {
            task,
            title = Snippet(inputTitle, 120),
            body = Snippet(inputBody, task == "POLISH" ? 20000 : 4000),
            mood
        };
    }

    internal static async Task<IResult> Suggest(AiRequest r, ClaimsPrincipal u, Store s, AiClient client, CancellationToken ct)
    {
        if (!r.Consent) throw Rule.Bad("Cần xác nhận gửi nội dung đã chọn đến Gemini.");
        var context = await Prepare(r, Rule.User(u), s, ct);
        return Results.Ok(await client.Generate(r.Task!, context, ct));
    }
    internal static async Task<IResult> PrepareContext(AiRequest request, ClaimsPrincipal user, Store s, CancellationToken ct)
        => Results.Ok(await Prepare(request, Rule.User(user), s, ct));
}
