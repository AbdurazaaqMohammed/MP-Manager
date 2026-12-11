.class public Lcom/example/ParameterBoundaries;
.super Ljava/lang/Object;

.field public count:I

.method public invokeFits()V
    .locals 11
    invoke-virtual {p0}, Ljava/lang/Object;->hashCode()I
    return-void
.end method

.method public invokeTooHigh()V
    .locals 12
    invoke-virtual {p0}, Ljava/lang/Object;->hashCode()I
    return-void
.end method

.method public const4Fits()I
    .locals 11
    const/4 p0, 0x1
    return p0
.end method

.method public const4TooHigh()I
    .locals 12
    const/4 p0, 0x1
    return p0
.end method

.method public fieldFits()I
    .locals 7
    iget v0, p0, Lcom/example/ParameterBoundaries;->count:I
    iput v0, p0, Lcom/example/ParameterBoundaries;->count:I
    return v0
.end method

.method public fieldTooHigh()I
    .locals 8
    iget v0, p0, Lcom/example/ParameterBoundaries;->count:I
    iput v0, p0, Lcom/example/ParameterBoundaries;->count:I
    return v0
.end method

.method public byteReturnTooHigh()Ljava/lang/Object;
    .locals 252
    return-object p0
.end method

.method public explicitAlias()Ljava/lang/Object;
    .locals 1
    return-object v1
.end method

.method public static explicitWideAlias(J)J
    .locals 1
    return-wide v1
.end method

.method public static implicitWideAlias(J)J
    .locals 1
    const-wide/16 v0, 0x0
    return-wide v0
.end method

.method public static mixedRange(Ljava/lang/Object;)V
    .locals 1
    const/4 v0, 0x0
    invoke-static/range {v0 .. p0}, Lcom/example/ParameterBoundaries;->pair(Ljava/lang/Object;Ljava/lang/Object;)V
    return-void
.end method

.method public static parameterRange(Ljava/lang/Object;Ljava/lang/Object;)V
    .locals 1
    invoke-static/range {p0 .. p1}, Lcom/example/ParameterBoundaries;->pair(Ljava/lang/Object;Ljava/lang/Object;)V
    return-void
.end method

.method public static localRange(Ljava/lang/Object;)V
    .locals 2
    const/4 v0, 0x0
    const/4 v1, 0x0
    invoke-static/range {v0 .. v1}, Lcom/example/ParameterBoundaries;->pair(Ljava/lang/Object;Ljava/lang/Object;)V
    return-void
.end method

.method public static pair(Ljava/lang/Object;Ljava/lang/Object;)V
    .locals 0
    return-void
.end method

.method public static arrayParameters([J[D)Ljava/lang/Object;
    .locals 10
    return-object p0
.end method

.method public static wideParameters(JD)J
    .locals 8
    return-wide p0
.end method

.method public static wideParametersTooHigh(JD)J
    .locals 9
    return-wide p0
.end method

.method public static stringsAreNotRegisters()Ljava/lang/String;
    .locals 1
    const-string v0, "v123 p999 # \"v888\"" # p777 v999
    return-object v0
.end method

.method public static nestedMetadata(Ljava/lang/String;)Ljava/lang/String;
    .locals 1
    .param p0, "name"
        .annotation runtime Lcom/example/Outer;
            nested = .subannotation Lcom/example/Inner;
                value = "v234 p999"
            .end subannotation
        .end annotation
    .end param
    return-object p0
.end method

.method public static registers()V
    .registers 4
    return-void
.end method
