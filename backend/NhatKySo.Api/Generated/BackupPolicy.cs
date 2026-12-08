using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class BackupPolicy
{
    public int Id { get; set; }

    public int QuotaMb { get; set; }

    public int MaxVersions { get; set; }

    public int RetentionDays { get; set; }

    public int WarningPercent { get; set; }
}
