.class public Lcom/example/FieldBoundaries;
.super Ljava/lang/Object;

.field public static count:I
.field public static total:J
.field public static ratio:F
.field public static precise:D
.field public static value:Ljava/lang/Object;

.method public static ints()V
    .locals 253
    sget v0, Lcom/example/FieldBoundaries;->count:I
    sput v0, Lcom/example/FieldBoundaries;->count:I
    return-void
.end method

.method public static longs()V
    .locals 253
    sget-wide v0, Lcom/example/FieldBoundaries;->total:J
    sput-wide v0, Lcom/example/FieldBoundaries;->total:J
    return-void
.end method

.method public static floats()V
    .locals 253
    sget v0, Lcom/example/FieldBoundaries;->ratio:F
    sput v0, Lcom/example/FieldBoundaries;->ratio:F
    return-void
.end method

.method public static doubles()V
    .locals 253
    sget-wide v0, Lcom/example/FieldBoundaries;->precise:D
    sput-wide v0, Lcom/example/FieldBoundaries;->precise:D
    return-void
.end method

.method public static objects()V
    .locals 253
    sget-object v0, Lcom/example/FieldBoundaries;->value:Ljava/lang/Object;
    sput-object v0, Lcom/example/FieldBoundaries;->value:Ljava/lang/Object;
    return-void
.end method

.method public static tooHigh()V
    .locals 254
    sget v0, Lcom/example/FieldBoundaries;->count:I
    sput v0, Lcom/example/FieldBoundaries;->count:I
    return-void
.end method

.method public static combinedFits()V
    .locals 249
    sget-wide v0, Lcom/example/FieldBoundaries;->total:J
    sput-wide v0, Lcom/example/FieldBoundaries;->total:J
    return-void
.end method

.method public static combinedTooHigh()V
    .locals 250
    sget v0, Lcom/example/FieldBoundaries;->count:I
    sput v0, Lcom/example/FieldBoundaries;->count:I
    return-void
.end method

.method public static dexCountTooHigh()V
    .locals 65535
    sget v0, Lcom/example/FieldBoundaries;->count:I
    return-void
.end method
