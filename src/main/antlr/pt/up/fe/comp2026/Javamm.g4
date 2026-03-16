grammar Javamm;

@header {
    package pt.up.fe.comp2026;
}

CLASS : 'class' ;
INT : 'int' ;
STATIC : 'static' ;
RETURN : 'return' ;
PACKAGE: 'package';
IMPORT: 'import';
PUBLIC: 'public';

INTEGER : '0' | [1-9][0-9]* ;
ID : [a-zA-Z$_][a-zA-Z0-9_$]* ;

WS : [ \t\n\r\f]+ -> skip ;

SINGLE_COMMENT: '//' ~[\r\n]*-> skip;
BLOCK_COMMENT : '/*' .*? '*/' -> skip;

program
    : stmt+ EOF
    | importDecl? packageDecl classNode=classDecl EOF
    ;

importDecl:
    IMPORT ID ';'
;

//package is mandatory
packageDecl
    : PACKAGE path += ID ('.' path +=ID)* ';'
    ;

classDecl
    : CLASS name=ID
        '{'
        methodDecl
        '}'
    ;

varDecl
    : typeNode = type name=ID ';'
    ;

param
    : typeNode = type name=ID
;

type
    : name = INT;

methodDecl locals[boolean isStatic=false]
    : visibility=PUBLIC (STATIC {$isStatic=true;})?
        returnType = type name=ID
        '(' params = param  ')'
        '{' varDecl* stmt* '}'
    ;

stmt
    : expr ';' #Single_Stmt
    | var = ID '=' expr ';' #AssignStmt //
    | RETURN expr ';' #ReturnStmt
    ;

expr
    : '(' expr ')' #Parenthesis_Expr
    | 'new' name=ID '(' (expr (',' expr)* )? ')' #New_Object
    | value = 'this' #Object
    | '!' expr #Negation
    | op=('++' | '--' | '+' | '-') value=ID #Unary_Op
    | expr op=('*' | '/' | '%') expr #Binary_Op
    | expr op=('+' | '-') expr #Binary_Op
    | expr op=('>' | '<' | '>=' | '<=') expr #Binary_Op
    | expr op=('==' | '!=') expr #Binary_Op
    | expr op='&&' expr #Binary_Op
    | expr op='||' expr #Binary_Op
    | value=INTEGER #IntegerLiteral
    | name=ID #VarRefExpr
    ;



