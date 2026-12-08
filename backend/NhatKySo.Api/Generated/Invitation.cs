using System;
using System.Collections.Generic;

namespace NhatKySo.Api;

public partial class Invitation
{
    public Guid Id { get; set; }

    public Guid GroupId { get; set; }

    public string Email { get; set; } = null!;

    public string Status { get; set; } = null!;

    public DateTimeOffset CreatedAt { get; set; }

    public virtual ShareGroup Group { get; set; } = null!;
}
