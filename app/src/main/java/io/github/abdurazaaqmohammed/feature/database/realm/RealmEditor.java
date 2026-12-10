package io.github.abdurazaaqmohammed.feature.database.realm;

import androidx.annotation.Nullable;

import java.io.Closeable;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import io.realm.DynamicRealm;
import io.realm.DynamicRealmObject;
import io.realm.RealmConfiguration;
import io.realm.RealmFieldType;
import io.realm.RealmList;
import io.realm.RealmObjectSchema;
import io.realm.RealmResults;
import io.realm.RealmSchema;

import io.github.abdurazaaqmohammed.feature.sqlite.SqliteSave;

/**
 * Dynamic access to a Realm file, so any app schema can be browsed without
 * generated model classes.
 *
 * <p>Realm owns the file while it is open and keeps a transaction log; callers
 * work on an isolated copy, close the realm before saving, and re-open after a
 * save. Writes run through {@link DynamicRealm#executeTransaction}.</p>
 */
public final class RealmEditor implements Closeable {

    public static final int PAGE_SIZE = 100;

    private final File file;
    private final byte[] encryptionKey;
    private DynamicRealm realm;

    public RealmEditor(File file) {
        this(file, null);
    }

    public RealmEditor(File file, @Nullable byte[] encryptionKey) {
        if (file == null) throw new IllegalArgumentException("file == null");
        this.file = file;
        this.encryptionKey = encryptionKey;
    }

    public File file() {
        return file;
    }

    public boolean isOpen() {
        return realm != null && !realm.isClosed();
    }

    public void open() {
        RealmConfiguration.Builder builder = baseBuilder(file);
        if (encryptionKey != null && encryptionKey.length > 0) {
            builder.encryptionKey(encryptionKey);
        }
        realm = DynamicRealm.getInstance(builder.build());
    }

    private static RealmConfiguration.Builder baseBuilder(File target) {
        return new RealmConfiguration.Builder()
                .directory(target.getParentFile())
                .name(target.getName())
                .allowWritesOnUiThread(true)
                .allowQueriesOnUiThread(true);
    }

    /** Realm keeps a version counter; it is shown in the schema sheet. */
    public long version() {
        requireOpen();
        return realm.getVersion();
    }

    // ---------------------------------------------------------------- schema

    public static final class Field {
        public final String name;
        public final RealmFieldType type;
        public final boolean primaryKey;
        public final boolean required;
        public final boolean indexed;
        public final boolean list;
        public final boolean link;

        Field(String name, RealmFieldType type, boolean primaryKey, boolean required,
              boolean indexed, boolean list, boolean link) {
            this.name = name;
            this.type = type;
            this.primaryKey = primaryKey;
            this.required = required;
            this.indexed = indexed;
            this.list = list;
            this.link = link;
        }

        public String describe() {
            StringBuilder out = new StringBuilder(type.name());
            if (list) out.append(" · LIST");
            if (primaryKey) out.append(" · PRIMARY KEY");
            if (required) out.append(" · REQUIRED");
            if (indexed) out.append(" · INDEX");
            return out.toString();
        }
    }

    public static final class ClassInfo {
        public final String name;
        public final boolean embedded;
        public final List<Field> fields;
        public final String primaryKey;

        ClassInfo(String name, boolean embedded, List<Field> fields, @Nullable String primaryKey) {
            this.name = name;
            this.embedded = embedded;
            this.fields = Collections.unmodifiableList(fields);
            this.primaryKey = primaryKey;
        }

        public Field field(String fieldName) {
            if (fieldName == null) return null;
            for (Field field : fields) {
                if (field.name.equals(fieldName)) return field;
            }
            return null;
        }
    }

    public List<ClassInfo> loadClasses() {
        requireOpen();
        RealmSchema schema = realm.getSchema();
        List<RealmObjectSchema> raw = new ArrayList<>(schema.getAll());
        raw.sort(Comparator.comparing(RealmObjectSchema::getClassName, String.CASE_INSENSITIVE_ORDER));
        List<ClassInfo> classes = new ArrayList<>();
        for (RealmObjectSchema objectSchema : raw) {
            List<Field> fields = new ArrayList<>();
            String primaryKey = objectSchema.hasPrimaryKey() ? objectSchema.getPrimaryKey() : null;
            for (String fieldName : objectSchema.getFieldNames()) {
                RealmFieldType type = objectSchema.getFieldType(fieldName);
                fields.add(new Field(fieldName, type,
                        fieldName.equals(primaryKey),
                        objectSchema.isRequired(fieldName),
                        hasIndex(objectSchema, fieldName),
                        type == RealmFieldType.LIST,
                        type == RealmFieldType.OBJECT || type == RealmFieldType.LINKING_OBJECTS));
            }
            fields.sort(Comparator.comparing(f -> f.name.toLowerCase(Locale.ROOT)));
            classes.add(new ClassInfo(objectSchema.getClassName(), objectSchema.isEmbedded(),
                    fields, primaryKey));
        }
        return classes;
    }

    private static boolean hasIndex(RealmObjectSchema schema, String field) {
        try {
            return schema.hasIndex(field);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------ data

    public static final class Page {
        public final ClassInfo type;
        public final List<String> fieldNames;
        public final List<String[]> rows;
        public final List<DynamicRealmObject> objects;
        public final int totalRows;
        public final int pageIndex;
        public final int pageCount;

        Page(ClassInfo type, List<String> fieldNames, List<String[]> rows,
             List<DynamicRealmObject> objects, int totalRows, int pageIndex, int pageCount) {
            this.type = type;
            this.fieldNames = fieldNames;
            this.rows = rows;
            this.objects = objects;
            this.totalRows = totalRows;
            this.pageIndex = pageIndex;
            this.pageCount = pageCount;
        }
    }

    public Page loadPage(String className, int requestedPage) {
        requireOpen();
        ClassInfo info = infoFor(className);
        if (info == null) throw new IllegalArgumentException("Unknown type: " + className);
        RealmResults<DynamicRealmObject> results = realm.where(className).findAll();
        results.load();
        int total = results.size();
        int pageCount = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));
        List<String> names = new ArrayList<>();
        for (Field field : info.fields) names.add(field.name);
        List<String> rows = new ArrayList<>();
        List<String[]> values = new ArrayList<>();
        List<DynamicRealmObject> objects = new ArrayList<>();
        int start = page * PAGE_SIZE;
        int end = Math.min(total, start + PAGE_SIZE);
        for (int i = start; i < end; i++) {
            DynamicRealmObject object = results.get(i);
            String[] row = new String[names.size()];
            for (int c = 0; c < names.size(); c++) row[c] = display(object, names.get(c));
            values.add(row);
            objects.add(object);
        }
        return new Page(info, names, values, objects, total, page, pageCount);
    }

    private ClassInfo infoFor(String className) {
        for (ClassInfo info : loadClasses()) {
            if (info.name.equals(className)) return info;
        }
        return null;
    }

    /** Formats a Realm value for the table grid. */
    public static String display(DynamicRealmObject object, String fieldName) {
        try {
            Object value = object.get(fieldName);
            if (value == null) return null;
            if (value instanceof byte[]) {
                return "[BLOB · " + ((byte[]) value).length + " bytes]";
            }
            if (value instanceof Date) return value.toString();
            if (value instanceof DynamicRealmObject) {
                return "→ " + ((DynamicRealmObject) value).getType();
            }
            if (value instanceof RealmList) {
                return "[list · " + ((RealmList<?>) value).size() + "]";
            }
            return String.valueOf(value);
        } catch (Exception e) {
            return "?";
        }
    }

    // -------------------------------------------------------------- mutation

    public void insertRow(String className, java.util.Map<String, Object> values) {
        requireOpen();
        realm.executeTransaction(r -> {
            io.realm.RealmObjectSchema schema = r.getSchema().get(className);
            if (schema == null) throw new IllegalArgumentException("Unknown type: " + className);
            DynamicRealmObject object;
            String primaryKey = null;
            if (schema.hasPrimaryKey()) {
                primaryKey = schema.getPrimaryKey();
                Object keyValue = values.get(primaryKey);
                if (keyValue == null) {
                    throw new IllegalArgumentException(
                            "A value for the primary key '" + primaryKey + "' is required");
                }
                object = r.createObject(className, keyValue);
            } else {
                object = r.createObject(className);
            }
            for (java.util.Map.Entry<String, Object> entry : values.entrySet()) {
                // Realm fixes the primary key at creation; assigning it again
                // throws even when the value is unchanged.
                if (entry.getKey().equals(primaryKey)) continue;
                if (entry.getValue() == null) continue;
                object.set(entry.getKey(), entry.getValue());
            }
        });
    }

    public void updateRow(DynamicRealmObject object, java.util.Map<String, Object> values) {
        requireOpen();
        if (object == null || !object.isValid()) {
            throw new IllegalArgumentException("This row is no longer available");
        }
        realm.executeTransaction(r -> {
            for (java.util.Map.Entry<String, Object> entry : values.entrySet()) {
                if (entry.getValue() == null) {
                    object.setNull(entry.getKey());
                } else {
                    object.set(entry.getKey(), entry.getValue());
                }
            }
        });
    }

    public void deleteRow(DynamicRealmObject object) {
        requireOpen();
        if (object == null || !object.isValid()) {
            throw new IllegalArgumentException("This row is no longer available");
        }
        realm.executeTransaction(r -> object.deleteFromRealm());
    }

    /** Deletes every row of a class; the type itself stays. */
    public void clearClass(String className) {
        requireOpen();
        realm.executeTransaction(r -> r.where(className).findAll().deleteAllFromRealm());
    }

    // ---------------------------------------------------------------- schema

    public void createClass(String className) {
        requireOpen();
        validateName(className);
        realm.executeTransaction(r -> r.getSchema().create(className));
    }

    public void deleteClass(String className) {
        requireOpen();
        realm.executeTransaction(r -> r.getSchema().remove(className));
    }

    public void addField(String className, String fieldName, RealmFieldType type,
                         boolean primaryKey, boolean required) {
        requireOpen();
        validateName(fieldName);
        realm.executeTransaction(r -> {
            RealmObjectSchema schema = requireType(r, className);
            SchemaMapping mapping = SchemaMapping.of(type);
            RealmObjectSchema target = schema.addField(fieldName, mapping.clazz);
            if (required) target.setRequired(fieldName, true);
            if (primaryKey) target.addPrimaryKey(fieldName);
        });
    }

    public void removeField(String className, String fieldName) {
        requireOpen();
        realm.executeTransaction(r -> requireType(r, className).removeField(fieldName));
    }

    public void renameField(String className, String oldName, String newName) {
        requireOpen();
        validateName(newName);
        realm.executeTransaction(r ->
                requireType(r, className).renameField(oldName, newName));
    }

    public void renameClass(String className, String newName) {
        requireOpen();
        validateName(newName);
        realm.executeTransaction(r -> requireType(r, className).setClassName(newName));
    }

    private static RealmObjectSchema requireType(DynamicRealm realm, String className) {
        RealmObjectSchema schema = realm.getSchema().get(className);
        if (schema == null) throw new IllegalArgumentException("Unknown type: " + className);
        return schema;
    }

    private static void validateName(String name) {
        if (name == null || !name.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException(
                    "Names start with a letter or underscore and contain letters, digits or _");
        }
    }

    /** Java classes accepted by {@link RealmObjectSchema#addField}. */
    static final class SchemaMapping {
        final Class<?> clazz;

        private SchemaMapping(Class<?> clazz) {
            this.clazz = clazz;
        }

        static SchemaMapping of(RealmFieldType type) {
            switch (type) {
                case INTEGER:
                    return new SchemaMapping(Long.class);
                case BOOLEAN:
                    return new SchemaMapping(Boolean.class);
                case STRING:
                    return new SchemaMapping(String.class);
                case BINARY:
                    return new SchemaMapping(byte[].class);
                case DATE:
                    return new SchemaMapping(Date.class);
                case FLOAT:
                    return new SchemaMapping(Float.class);
                case DOUBLE:
                    return new SchemaMapping(Double.class);
                case DECIMAL128:
                    return new SchemaMapping(org.bson.types.Decimal128.class);
                case OBJECT_ID:
                    return new SchemaMapping(org.bson.types.ObjectId.class);
                case UUID:
                    return new SchemaMapping(java.util.UUID.class);
                default:
                    throw new IllegalArgumentException(
                            "Adding a " + type.name() + " field needs a target type");
            }
        }
    }

    /** Field types the schema editor can create without a generated model. */
    public static List<RealmFieldType> addableTypes() {
        List<RealmFieldType> types = new ArrayList<>();
        Collections.addAll(types, RealmFieldType.INTEGER, RealmFieldType.BOOLEAN,
                RealmFieldType.STRING, RealmFieldType.BINARY, RealmFieldType.DATE,
                RealmFieldType.FLOAT, RealmFieldType.DOUBLE, RealmFieldType.DECIMAL128,
                RealmFieldType.OBJECT_ID, RealmFieldType.UUID);
        return types;
    }

    // ------------------------------------------------------------- housekeeping

    /** Flushes pending writes; Realm commits per transaction already. */
    public void checkpoint() {
        if (realm == null || realm.isClosed()) return;
        realm.refresh();
    }

    @Override
    public void close() {
        if (realm == null) return;
        if (!realm.isClosed()) realm.close();
        realm = null;
    }

    private void requireOpen() {
        if (realm == null || realm.isClosed()) {
            throw new IllegalStateException("The Realm file is not open");
        }
    }

    /** True when the file name or header suggests encryption. */
    public static boolean maybeEncrypted(File file) {
        return file != null && file.isFile() && file.length() > 0;
    }

    public Set<String> allClassNames() {
        return realm == null ? Collections.emptySet()
                : realm.getSchema().getAll().stream()
                .map(RealmObjectSchema::getClassName)
                .collect(java.util.stream.Collectors.toSet());
    }
}
