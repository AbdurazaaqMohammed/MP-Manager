.class public Lcom/example/EntryExitBoundaries;
.super Ljava/lang/Object;

.method public static fits()I
    .locals 252
    const/4 v0, 0x1
    return v0
.end method

.method public static tooHigh()I
    .locals 253
    const/4 v0, 0x1
    return v0
.end method

.method public static wide()J
    .locals 252
    const-wide/16 v0, 0x1
    return-wide v0
.end method

.method public static object()Ljava/lang/Object;
    .locals 252
    const/4 v0, 0x0
    return-object v0
.end method

.method public static entryOnlyFits()V
    .locals 254
    return-void
.end method

.method public static entryOnlyTooHigh()V
    .locals 255
    return-void
.end method
