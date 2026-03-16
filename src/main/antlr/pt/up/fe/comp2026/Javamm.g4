grammar Javamm;

@header {
    package pt.up.fe.comp2026;
}

CLASS : 'class' ;
INT : 'int' ;
BOOL : 'bool' ;
STRING : 'string' ;
VOID : 'void' ;
DOUBLE : 'double' ;
FLOAT : 'float' ;
STATIC : 'static' ;
RETURN : 'return' ;
PACKAGE: 'package';
IMPORT: 'import';
PUBLIC: 'public';

INTEGER : '0' | [1-9][0-9]* ;
BOOLEAN : 'true' | 'false' ;
ID : [a-zA-Z$_][a-zA-Z0-9_$]* ;

WS : [ \t\n\r\f]+ -> skip ;

SINGLE_COMMENT: '//' ~[\r\n]*-> skip;
BLOCK_COMMENT : '/*' .*? '*/' -> skip;

program
    : stmt+ EOF
    | importDecl? packageDecl classNode=classDecl EOF
    ;

importDecl:
    IMPORT ID ';' #ImportStat
    ;

//package is mandatory
packageDecl
    : PACKAGE path += ID ('.' path +=ID)* ';' #PackageStat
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

parameters
    : param (',' param)*
;

type
    : type '[' ']'  #Array
    | name = INT    #Int
    | name = BOOL   #Bool
    | name = STRING #String
    | name = VOID   #Void
    | name = DOUBLE #Double
    | name = FLOAT  #Float
    | value = ID    #ID
    ;

methodDecl locals[boolean isStatic=false]
    : visibility=PUBLIC (STATIC {$isStatic=true;})?
        returnType = type name=ID
        '(' params = param  ')'
        '{' varDecl* stmt* '}'
    ;

stmt
    : expr ';' #Single_Stmt
    | var = ID '=' expr ';' #AssignStmt
    | RETURN expr ';' #ReturnStmt
    ;

expr
    : '(' expr ')' #Parenthesis_Expr
    | 'new' name=ID '(' (expr (',' expr)* )? ')' #New_Object
    | value = 'this' #Object
    | expr '.' value=ID #Access_Object
    | name=ID '(' parameters? ')' #Function_Call
    | expr '.' name=ID '(' parameters? ')' #Function_Call
    | '!' expr #Negation
    | op=('++' | '--' | '+' | '-') value=ID #Unary_Op
    | expr op=('*' | '/' | '%') expr #Binary_Op
    | expr op=('+' | '-') expr #Binary_Op
    | expr op=('>' | '<' | '>=' | '<=') expr #Binary_Op
    | expr op=('==' | '!=') expr #Binary_Op
    | expr op='&&' expr #Binary_Op
    | expr op='||' expr #Binary_Op
    | value=INTEGER #IntegerLiteral
    | value=BOOLEAN #BooleanLiteral
    | name=ID #VarRefExpr
    ;



