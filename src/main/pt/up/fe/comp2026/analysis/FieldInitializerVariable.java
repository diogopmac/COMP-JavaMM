package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class FieldInitializerVariable extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.VAR_DECL, this::visitVarDecl);
    }

    private Void visitVarDecl(JmmNode varDecl, SymbolTable table) {
        if (!JmmKind.CLASS_DECL.check(varDecl.getParent())) return null;

        var children = varDecl.getChildren();
        if (children.size() < 2) return null;

        var typeNode = children.get(0);
        var initExpr = children.get(1);

        try {
            var leftType = TypeUtils.convertType(typeNode);
            var rightType = TypeUtils.with(table).getExprType(initExpr);

            if (!leftType.equals(rightType)) {
                addReport(newError(initExpr, String.format(
                        "Cannot assign '%s' to field of type '%s'.",
                        rightType.toString(), leftType.toString()
                )));
            }
        } catch (Exception e) {}

        return null;
    }
}