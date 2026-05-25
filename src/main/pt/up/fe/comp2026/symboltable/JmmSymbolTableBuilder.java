package pt.up.fe.comp2026.symboltable;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.Signature;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.Visibility;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmArrayType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmClassType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.report.Report;
import pt.up.fe.comp.jmm.report.Stage;
import pt.up.fe.comp.jmm.utils.Attributes;
import pt.up.fe.comp2026.ast.NodeUtils;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmAttributes;
import pt.up.fe.specs.util.SpecsCheck;

import java.util.*;

import static pt.up.fe.comp2026.jmm.ast.JmmKind.*;

public class JmmSymbolTableBuilder {

    private final JmmNode root;
    private final Importer importer;
    public String className;
    private final List<Report> reports;
    private final List<String> imports;
    private final Map<String, String> declaredClasses;

    /**
     * Only build() can create new instances, this ensures that each instance is used only once,
     * and we do not have to worry about "cleaning state".
     */
    private JmmSymbolTableBuilder(JmmNode root) {
        this.root = root;
        reports = new ArrayList<>();
        imports = new ArrayList<>();
        declaredClasses = new HashMap<>();
        this.importer = Importer.fromThisClassPath();
    }

    private static Report newError(JmmNode node, String message) {
        return Report.newError(
                Stage.SEMANTIC,
                NodeUtils.getLine(node),
                NodeUtils.getColumn(node),
                message,
                null);
    }

    public static SymbolTableBuilderResult build(JmmNode root) {
        return new JmmSymbolTableBuilder(root).buildInternal();
    }

    private SymbolTableBuilderResult buildInternal() {


        var packageDecl = root.getChildren(PACKAGE_DECL).getFirst();
        var packagePathList = packageDecl.getObjectAsList("path", String.class);
        var packagePath = String.join(".", packagePathList);

        var classDecl = root.getObject("classNode", JmmNode.class);
        SpecsCheck.checkArgument(CLASS_DECL.check(classDecl), () -> "Expected a class declaration: " + classDecl);

        this.className = classDecl.get("name");
        var fullyQualifiedName = packagePath + "." + className;

        // Check if className is available
        if (declaredClasses.containsKey(className)) {
            reports.add(newError(root, "'" + className + "' is already defined in this compilation unit"));
        }
        declaredClasses.put(className, fullyQualifiedName);

        var importAll = root.getChildren(IMPORT_DECL).stream()
                .map(imp -> String.join(".", imp.getObjectAsList("path", String.class)))
                .distinct()
                .toList();
        // Check if imported classes actually exist
        for (var imp : importAll) {
            if (!importer.isImplicitImport(imp) && !importer.inClassPath(imp)) {
                reports.add(newError(root, "Imported class '" + imp + "' does not exist"));
            }
        }
        imports.addAll(importAll);

        // Get super class
        String superQualifiedName = classDecl.hasAttribute("extname") ? getSuperFullyQualifiedName(classDecl) : null;

        var methods = buildMethods(classDecl);
        var fields = buildFields(classDecl);

        var symbolTable = new JmmSymbolTable(imports, fullyQualifiedName, superQualifiedName, fields, methods, importer);

        return new SymbolTableBuilderResult(symbolTable, reports);
    }

    private List<MethodSymbol> buildMethods(JmmNode classDecl) {
        LinkedHashMap<MethodSymbol, String> methods = new LinkedHashMap<>();

        for (JmmNode method : classDecl.getChildren(METHOD_DECL)) {
            String methodName = method.get("name");
            MethodSymbol methodSymbol = buildMethod(method);
            if (methods.containsKey(methodSymbol)) {
                reports.add(newError(classDecl, "Method '" + methodName + "' is already defined in this compilation unit"));
            }
            else methods.put(methodSymbol, methodName);
        }

        return new ArrayList<>(methods.keySet());
    }

    private List<Symbol> buildFields(JmmNode classDecl) {
        LinkedHashMap<String, Symbol> fields = new LinkedHashMap<>();

        for (var varDecl : classDecl.getChildren(VAR_DECL)) {
            var name = varDecl.get("name");
            if (fields.containsKey(name)) {
                reports.add(newError(classDecl, "Duplicate field '" + name + "'"));
            }
            else {
                fields.put(name, new Symbol(
                        normaliseType(TypeUtils.convertType(varDecl.getChildren(TYPE).getFirst())),
                        name));
                }
            }

        return new ArrayList<>(fields.values());
    }

    private MethodSymbol buildMethod(JmmNode method) {
        var methodName = method.get("name");

        var returnType = normaliseType(TypeUtils.convertType(method.getChildren(TYPE).getFirst()));

        LinkedHashMap<String, Symbol> paramMap = new LinkedHashMap<>();
        for (var param : method.getChildren(PARAMS).getFirst().getChildren(PARAM)) {
            var name = param.get(JmmAttributes.PARAM.NAME);
            if (paramMap.containsKey(name)) {
                reports.add(newError(param, String.format("Parameter '%s' is defined more than once.", name)));
            } else {
                paramMap.put(name, new Symbol(normaliseType(TypeUtils.convertType(param.getChildren(TYPE).getFirst())), name));
            }
        }
        List<Symbol> params = new ArrayList<>(paramMap.values());

        LinkedHashMap<String, Symbol> localMap = new LinkedHashMap<>();
        for (var local : method.getChildren(VAR_DECL)) {
            var name = local.get(JmmAttributes.VAR_DECL.NAME);
            if (localMap.containsKey(name)) {
                reports.add(newError(local, String.format("Local variable '%s' is defined more than once.", name)));
            } else if (paramMap.containsKey(name)) {
                reports.add(newError(local, String.format("Local variable '%s' has same name as parameter.", name)));
            } else {
                localMap.put(name, new Symbol(normaliseType(TypeUtils.convertType(local.getChildren(TYPE).getFirst())), name));
            }
        }
        List<Symbol> locals = new ArrayList<>(localMap.values());
        
        var visibility = method.hasAttribute("visibility") ?
            switch (method.get("visibility")) {
                case "public" -> Visibility.PUBLIC;
                case "protected" -> Visibility.PROTECTED;
                case "private" -> Visibility.PRIVATE;
                default -> null;
        } : Visibility.PACKAGE_PROTECTED;


        var isStatic = method.getBoolean(JmmAttributes.METHOD_DECL.IS_STATIC, false);

        return new MethodSymbol(methodName, returnType, params, locals, isStatic, visibility);
    }

    private String getSuperFullyQualifiedName(JmmNode classDecl) {
        var superName = classDecl.get("extname");

        // if the extended class is an implicit class (like object), just return the simple name
        if (importer.isImplicitImport(superName)) return superName;

        String superQualifiedName = imports.stream()
                .filter(imp -> imp.endsWith('.' + superName))
                .findFirst()
                .orElse(null);
        if (superQualifiedName == null) {
            this.reports.add(newError(classDecl, "'" + superName + "' is not a super class"));
        }
        return superQualifiedName;
    }

    // Function to get the fully qualified name from the object, either from same file or imports
    private JmmType normaliseType(JmmType type) {
        if (!type.isClass()) return type;

        // if it is from own class, just get the fully qualified name
        var name = type.asClass().name();
        if (name.equals(className)) {
            return JmmClassType.ofInstance(declaredClasses.get(className), false);
        }

        // if not, find the imported classes' fully qualified name
        return imports.stream().filter(i -> i.endsWith("." + name))
                .findFirst().<JmmType>map(i -> JmmClassType.ofInstance(i, true))
                .orElse(type);
    }

}
