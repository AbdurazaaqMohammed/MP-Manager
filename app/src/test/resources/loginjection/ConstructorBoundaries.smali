.class public Lcom/example/ConstructorBoundaries;
.super Ljava/lang/Object;

.field public count:I

.method public constructor <init>()V
    .locals 11
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public constructor <init>(I)V
    .locals 12
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public constructor <init>(B)V
    .locals 0
    invoke-direct {p0}, Lcom/example/ConstructorBoundaries;-><init>()V
    return-void
.end method

.method public constructor <init>(Ljava/lang/String;)V
    .locals 1
    .param p1, "name"
    new-instance v0, Ljava/lang/Object;
    invoke-direct {v0}, Ljava/lang/Object;-><init>()V
    invoke-direct/range {p0 .. p0}, Ljava/lang/Object;-><init>()V
    new-instance v0, Ljava/lang/Object;
    invoke-direct {v0}, Ljava/lang/Object;-><init>()V
    const/4 v0, 0x1
    iput v0, p0, Lcom/example/ConstructorBoundaries;->count:I
    iget v0, p0, Lcom/example/ConstructorBoundaries;->count:I
    return-void
.end method

.method public constructor <init>(J)V
    .locals 1
    const/4 v0, 0x1
    iput v0, p0, Lcom/example/ConstructorBoundaries;->count:I
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public constructor <init>(F)V
    .locals 1
    move-object v0, p0
    invoke-direct {v0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public constructor <init>(S)V
    .locals 1
    move-object v0, p0
    new-instance p0, Ljava/lang/Object;
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    invoke-direct {v0}, Ljava/lang/Object;-><init>()V
    return-void
.end method

.method public constructor <init>(Z)V
    .locals 0
    if-eqz p1, :other
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    goto :end
    :other
    invoke-direct {p0}, Ljava/lang/Object;-><init>()V
    :end
    return-void
.end method
