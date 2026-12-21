/**
 * Define a grammar for the CRML language
 */
grammar crml;

definition : definition_type id 'is' dependency* '{'
		(element_def)* 
		'}'  ';' EOF;	

dependency 
	: id 'union' # SingleDependency
	|'flatten' '{' id (',' id)* '}' 'union' # DependencySet
	;

definition_type : 'model' | 'package' | 'library'; // should we keep library?

element_def 
	: comment # CommentElement //TODO
	| template # TemplateElement //TODO
	| class_def # ClassElement
	| uninstantiated_def # UninstantiatedElement //TODO
	| type_def # TypeElement //TODO
	| operator # OperatorElement //TODO
	| var_def # VaraibleElement //TODO
	| category # CategoryElement //TODO
	| association # AssociationElement 
	;
	
class_def : partial='partial'? 'class' id ('is'|'=') ('{' class_var_def+ '}' extension? )';' ;

extension 
	: 'extends' extensions+=extension_instance (',' extensions+=extension_instance)*
	;

extension_instance : type class_params?;

type_def : partial='partial'? 'type' id 'is' id ('(' type_param (',' type_param)* ')')? type_alias? ';';

// The parameter names (SIUnit, userUnit, rate, offset, u) and the form of their
// values are checked by validation rules, not by the grammar.
type_param : name=id '=' value=exp ;

type_alias : prefix = 'alias' alias? | alias;

uninstantiated_def : static_qualifier (type id (',' id)* | structure_type id (',' id)* )';' ; //TODO

static_qualifier : 'parameter' ; //TODO

category : 'Category' id '=' '{' category_pair (',' category_pair)* '}' ';'; //TODO

category_pair : '(' op ',' op ')'; //TODO

association : 'Category' empty_set c_set=id 'is' 'associate' c_name=id 'with' c_op_name=user_keyword ';';
 
var_def : cnst='constant'? var_qualifier? type id  (arg_list | ('is'|'=') (exp | is_external = 'external' alias?))? ';' ;

// Both square brackets are optional so that the parses sees the id as an
// alias if any or both are missing, and can then inform the user about it.
alias : '['? id ']'?;

operator : 'Operator' (name=id ('='|'is') 'new'? 'Operator' )? '[' domain=type ']' operator_def ';' ;

template : 'Template' args+=template_parameter+ '=' value=exp ';' ; //TODO

template_parameter 
	: name=id # TemplateParameter
	| kw=user_keyword # TemplateKeyword
	;

class_params : '(' (id '=' exp)+ ')'; //TODO

operator_def
	: args+=operator_parameter+ '=' apply_category? value=exp # NaturalOperatorDef
	| '(' (args+=operator_parameter_program (',' args+=operator_parameter_program )* )? ')'  '=' apply_category? value=exp # ProgramOperatorDef
	;

operator_parameter 
	: domain=type name=id # OperatorParameter
	| kw=user_keyword # OperatorKeyword
	;

operator_parameter_program: domain=type name=id ;

apply_category : 'apply' assoc=id 'on'; //TODO
	 
class_var_def 
	: var_def 
	|'alias' id ';' //TODO
	| comment //TODO
	| 'forbid' (op| op) (',' (op| op))* ';' //TODO
	| uninstantiated_def  //TODO
	;

var_qualifier : 'fixed'; //TODO: is this something that is now the constant?

// Change: at some point, it allowed exp and arg_list, now it is just expt, to make the processing simpler
// WARNING: note that if a single value is provided in parenthesis, it may look like an arg_list, but it is a sub-expression
arg_list : '(' (id ('='| 'is') exp) (',' id ('='| 'is') exp)* ')' ; //TODO

// A path to a member of an object: a name followed by one or more members
// (sys.pumps.nocav). A single name is the id alternative of exp. No
// subscripts: CRML has no indexing (see PATH_ACCESS_SPEC.md, section 3).
crml_component_reference : id ( '.' id )+ ;

type :   (builtin_type | id ) isset=empty_set?;

builtin_type : 'Integer' |'Real' | 'Boolean' | 'String' | 'Clock' | 'Set' | 'Period' |'Periods'| 'Event' | 'Requirement';

structure_type : 'type' | 'class';

external_type : type | structure_type ; //Unused?

boolean_value : 'true' |'false' | 'undecided' | 'undefined' ;

// Can't use named contexts as then no visitExp is generated and processing becomes unnecessary complicated.
constant 
	: boolean_value 
	| string 
	| number alias?
	| time 
	;

time : 'time';

//TODO: Why is this separed to an 
set_def : '{' (exp (',' exp)*)? '}' ;

empty_set : '{' '}';

sub_exp : '(' exp ')' alias?;

trim : 'trim' exp 'on' exp;

sum: 'sum' '(' exp (',' exp)+')' ;

when_exp : 'when' when_e=exp 'then' then_e=exp;

integrate : 'integrate' exp 'on' exp;

duration : 'duration' exp 'on' exp;

// Can't use named contexts as then no visitExp is generated and processing becomes unnecessary complicated.
// TODO: Operator precendence has to be cleaned up
exp 
 	: sub_exp //# SubExpression
	| constant //# ConstantExpression
	| sum //# SumExpression
	| trim //# TrimExpression
	| p1=exp 'proj' ('(' opt=exp ')')?  p2=exp 
	| period_op //# PoeriodOperationExpression
	| collection=exp '.''element'
	//| 'apply' cat=id 'on' '(' exp ')'
//TODO: with master on pre
// Unary operations
	| lhs=exp uop0=('start' | 'end')
// Constructor with a value: a prefix operator binding like the unary ones, so
// its value is one operand (b1, not b, -25.8, P end, x.element, [a, b], (e)),
// and binary and user-keyword operators apply to the constructed value:
// 'from' new Clock b1 'until' new Clock b2 is 'from' (new Clock b1) 'until' (new Clock b2).
// Must stay after the postfix alternatives above, or new Boolean P end would
// read as (new Boolean P) end.
	| head=constructor_head rhs=exp
// The constructor without a value. Must come after the one with a value: ANTLR
// resolves an ambiguity in favour of the earlier alternative, and
// new Integer -25.8 also reads as (new Integer) - 25.8. Being a primary
// alternative, its position has no effect on precedence.
	| constructor //# ConstructorExpression
	| uop1=('-' | '+' | 'par' ) rhs=exp //TODO do we need '+'?
	| uop2=('cos' | 'acos' | 'sin' | 'asin' ) rhs=exp
	| uop3=('exp' | 'log' | 'log10' | 'card') rhs=exp
	| uop4=('not' | 'tick' ) rhs=exp
// Binary operaotrs on sets (aggregators)
	| aggrop=('and'|'or'|'+'|'-'|'*') rhs=exp
// Binary operations
	| <assoc=right> lhs=exp bop0='^' rhs=exp
	| lhs=exp bop1=('*'|'/'|'mod') rhs=exp
	| lhs=exp bop2=('+'|'-') rhs=exp
	| lhs=exp bop3=('+'|'-') rhs=exp
	| lhs=exp bop4=('<'|'<='|'>='|'>'|'=='|'<>') rhs=exp
	| lhs=exp bop5=('and'|'or') rhs=exp
	| lhs=exp bop6='at' rhs=exp
	| lhs=exp bop8='union' rhs=exp
// Loosest: everything to its right is the condition, as the corpus writes it:
// c filter (a) and (b) is c filter ((a) and (b)).
	| lhs=exp bop7='filter' rhs=exp
//	| sqexp=exp? keyword=user_keyword+ (sqexp=exp?)+
 	| keyword=user_keyword rhs=exp //# UserRightExpression
	| lhs=exp keyword=user_keyword rhs=exp //# UserLeftBinaryExpression
	| lhs=exp keyword=user_keyword  //# UserLeftExpression
	| id 
 	| 'element' //# ElementExpression
	| 'terminate' //# TerminateExpression
	| when_exp //# WhenExpression
//	| exp 'at' at=exp // Moved to binary operator. Why was it separate?
 	| integrate //# IntegrateExpression
	| crml_component_reference //# ComponentReferenceExpression
	| if_exp //# IfExpression
	| set_def //# SetDefinitionExpression
	| 'evaluate' exp //# EvaluateExpression
	| duration //# DurationExpression
	;
 	 
iterator : name= ITERATOR;

if_exp : 'if' if_e=exp 'then' then_e=exp ('else' else_e=exp);

// The constructor without a value: 'new' T, or 'new' T (x = e, ...). The one
// with a value is the prefix alternative head=constructor_head rhs=exp of exp.
constructor : 'new' type arg_list?;

constructor_head : 'new' type;
	
period_op : lb=('['| ']') exp ',' exp rb=('['| ']') ; 

//right_op : 'start' | 'end';

// Needed for forbid and category
op : builtin_op|user_keyword ;

//TODO: Check operator precendence. (BooleanIntegration_no_ext.crml)
// Note: expressions DO NOT use this rule due to operator priority
// ALWAYS sync this with exp_un and exp_bin
builtin_op : 'and' | '*' | '+' | '-' | '/' | 'with' | 'master' | 'on' | 'filter'
				| '<=' | '<' | '>=' | '>' | '<>' | 'par' | '==' |
				'pre' | 'not'| '-' | 'card' | 'or' | '^' |
				'mod' |
				'exp' | 'log' | 'log10' |
				'cos' |'acos' | 'sin' | 'asin' |
				'at' ;





id: IDENT;
user_keyword : USER_KEYWORD;
comment : LINE_COMMENT;
number : UNSIGNED_NUMBER;
string : STRING;

IDENT : NONDIGIT ( DIGIT | NONDIGIT )* ;

USER_KEYWORD : '\'' (NONDIGIT|SYMBOL) (NONDIGIT|' '|SYMBOL|DIGIT)* '\'';

fragment CAPS :  'A' .. 'Z' ;
fragment LOWCASE :  'a' .. 'z' ;
fragment NONDIGIT : '_' | 'a' .. 'z' | 'A' .. 'Z' ;
fragment DIGIT : '0' .. '9' ;
fragment SYMBOL : '='|'>'|'<';

// Whitespace and comments

BOM : '\u00EF' '\u00BB' '\u00BF' ;

WS : ( ' ' | '\t' | NL )+ -> channel(HIDDEN)
  ;

LINE_COMMENT
    : '//' ( ~('\r'|'\n')* ) (NL|EOF) -> channel(HIDDEN)
    ;

ML_COMMENT
    :   '/*' (.)*? '*/' -> channel(HIDDEN)
    ;

fragment
NL: '\r\n' | '\n' | '\r';

STRING : '"' ( S_CHAR | S_ESCAPE )* '"' ;

fragment S_CHAR : NL | ~('\r' | '\n' | '\\' | '"'); // Unicode other than " and \

fragment Q_IDENT : '\'' ( Q_CHAR | S_ESCAPE ) ( Q_CHAR | S_ESCAPE | '"' )* '\'' ;

fragment Q_CHAR
   : NONDIGIT | DIGIT | '!' | '#' | '$' | '%' | '&' | '(' | ')' | '*'
   | '+' | ',' | '-' | '.' | '/' | ':' | ';' | '<' | '>' | '=' | '?'
   | '@' | '[' | ']' | '^' | '{' | '}' | '|' | '~' | ' '
   ;
fragment S_ESCAPE : '\\'
  ( '\'' | '"' | '?' | '\\' | 'a' | 'b' | 'f' | 'n' | 'r' | 't' | 'v')
  ;

fragment UNSIGNED_INTEGER : DIGIT+ ;
fragment EXPONENT : ( 'e' | 'E' ) ( '+' | '-' )? DIGIT+ ;

UNSIGNED_NUMBER : DIGIT+ ( '.' (DIGIT)* )? ( EXPONENT )? ;