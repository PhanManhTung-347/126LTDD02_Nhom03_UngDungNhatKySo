using System.Text.Json;

namespace NhatKySo.Api;

public static class BackupSnapshot
{
    public static ItemDto[] Read(string? json, Guid owner)
    {
        try
        {
            if (string.IsNullOrWhiteSpace(json)) throw Invalid();
            var items = JsonSerializer.Deserialize<ItemDto[]>(json, Rule.Json) ?? throw Invalid();
            var ids = new HashSet<Guid>();
            var days = new HashSet<DateOnly>();

            foreach (var item in items)
            {
                if (item is null || item.Id == Guid.Empty || !ids.Add(item.Id)
                    || item.IsDeleted || item.Data is not { ValueKind: JsonValueKind.Object }
                    || item.Kind is not ("DIARY" or "MOMENT" or "ACTIVITY" or "CATEGORY" or "GPS" or "PROFILE")
                    || item.MediaIds is null || item.MediaIds.Length > 10
                    || item.MediaIds.Any(id => id == Guid.Empty)
                    || item.MediaIds.Distinct().Count() != item.MediaIds.Length)
                    throw Invalid();

                if (item.Kind == "DIARY")
                {
                    if (item.LocalDay is not { } day || !days.Add(day)) throw Invalid();
                }
                else if (item.LocalDay is not null) throw Invalid();

                if (item.Kind == "PROFILE" && item.Id != owner) throw Invalid();
                if (item.Kind == "MOMENT" && item.MediaIds.Length != 1) throw Invalid();
                if (item.Kind == "PROFILE" && item.MediaIds.Length > 1) throw Invalid();
                if (item.Kind is not ("DIARY" or "MOMENT" or "PROFILE") && item.MediaIds.Length != 0)
                    throw Invalid();
            }

            return items;
        }
        catch (JsonException)
        {
            throw Invalid();
        }
        catch (NotSupportedException)
        {
            throw Invalid();
        }
    }

    private static ApiError Invalid() => new(409, "invalid_backup",
        "Bản sao lưu không hợp lệ. Dữ liệu và ảnh hiện tại được giữ nguyên.");
}
