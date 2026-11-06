package crml.compiler.translation;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.Map.Entry;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.antlr.v4.runtime.Token;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import crml.compiler.translation.CRMLTranslationException.InvalidUserTypeOpException;
import crml.compiler.translation.CRMLTranslationException.SIUnitMismatchException;
import crml.language.grammar.crmlBaseVisitor;
import crml.language.grammar.crmlParser;
import crml.language.grammar.crmlParser.AliasContext;
import crml.language.grammar.crmlParser.Category_pairContext;
import crml.language.grammar.crmlParser.Class_var_defContext;
import crml.language.grammar.crmlParser.DependencyContext;
import crml.language.grammar.crmlParser.Element_defContext;
import crml.language.grammar.crmlParser.ExpContext;
import crml.language.grammar.crmlParser.IdContext;
import crml.language.grammar.crmlParser.User_keywordContext;
import crml.language.util.Parser;
import crml.language.util.Parser.ParserResult;

public class crmlVisitorImpl extends crmlBaseVisitor<Value> {

	private Integer counter;

	// type mapping from CRML built-in to Modelica
	private HashMap<String, String> types_mapping;

	private HashMap<String, UserType> user_types;
	private Set<String> class_names = new HashSet<String>(); // the classes defined so far

	private HashMap<String, String> alias_to_user_type;

	private HashMap<String, String> var_to_val;

	// operator mapping CRML built-in to Modelica
	private HashMap<String, List<Signature>> operators_map;

	private VariableData variableTable;

	private HashMap<String, Signature> user_operators;

	// directories searched for libraries, and the libraries already translated
	private List<Path> libraryPath = new ArrayList<Path>();
	private Set<String> loadedLibraries = new HashSet<String>();
	private String libraryFile; // where findLibrary found the library, for messages

	// Periods variables bound to a FORM-L time locator block: name -> block output
	private HashMap<String, String> timeLocators = new HashMap<String, String>();

	private StringBuffer localFunctionCalls;

	private static final Logger logger = LogManager.getLogger();

	private CategoryMapping category_map;

	private String current_category = null;
	crmlParser parser;

	private String prefix = ""; // to keep track of variable prefix

	private String input_prefix;
	private String output_prefix;

	Boolean saveExtrnal = false;
	List<String> external_variables;

	public crmlVisitorImpl(crmlParser parser, List<String> external_variables, Boolean causal) {
		this(parser, causal);
		saveExtrnal = true;
		this.external_variables = external_variables;
	}

	/**
	 * 
	 * @param parser
	 * @param causal whether to genrerate input/output prefixes for every variable
	 *               in Modelica
	 */
	public crmlVisitorImpl(crmlParser parser, Boolean causal) {

		// FIXME check that class name and class file match

		this.parser = parser;

		if (causal) {
			input_prefix = "input";
			output_prefix = "output";
		} else {
			input_prefix = "";
			output_prefix = "";
		}
		;

		types_mapping = new HashMap<String, String>();

		// table for mapping CRML built in types to Modelica types
		types_mapping.put("Boolean", "CRMLtoModelica.Types.Boolean4");
		types_mapping.put("Period", "CRMLtoModelica.Types.CRMLPeriod");
		types_mapping.put("Periods", "CRMLtoModelica.Types.CRMLPeriods");
		types_mapping.put("Event", "CRMLtoModelica.Types.Event");
		types_mapping.put("Requirement", "CRMLtoModelica.Types.Boolean4");
		types_mapping.put("Clock", "CRMLtoModelica.Types.CRMLClock");
		types_mapping.put("Real", "Real");
		types_mapping.put("Integer", "Integer");
		types_mapping.put("String", "String");

		user_types = new HashMap<String, UserType>();

		alias_to_user_type = new HashMap<String, String>();

		var_to_val = new HashMap<String, String>();

		operators_map = OperatorMapping.get_operator_map();

		category_map = new CategoryMapping();

		localFunctionCalls = new StringBuffer();

		user_operators = new HashMap<String, Signature>();

		counter = 0; // used to create unique names for automatically generated blocks

		variableTable = new VariableData();
	}

	@Override
	public Value visitDefinition(crmlParser.DefinitionContext ctx) {
		StringBuffer buffer = new StringBuffer();

		// TODO support for library and package
		if (!ctx.definition_type().getText().equals("model"))
			throw new ParseCancellationException("library and package not implemented yet");

		buffer.append("model " + ctx.id().getText() + " \n");

		// load libraries and packages: their operators become part of the model
		buffer.append(loadDependencies(ctx.dependency()));

		List<Element_defContext> cL = ctx.element_def();

		for (Element_defContext e : cL)
			buffer.append(visit(e).toModelica());

		buffer.append(localFunctionCalls);

		buffer.append("end " + ctx.id().getText() + ";\n");

		return new Value(buffer.toString(), "Program");
	}

	/** Directories searched for the libraries a model depends on ('ETL' union ...). */
	public void addLibraryPath(Path dir) {
		if (dir != null && !libraryPath.contains(dir))
			libraryPath.add(dir);
	}

	private String loadDependencies(List<DependencyContext> dependencies) {
		StringBuffer buffer = new StringBuffer();
		for (DependencyContext d : dependencies)
			for (crmlParser.Library_nameContext l : d.library_name())
				buffer.append(loadLibrary(l.getText().replace("'", "")));
		return buffer.toString();
	}

	/**
	 * Translates the elements of a library, after its own dependencies, the first
	 * time a model depends on it.
	 */
	private String loadLibrary(String name) {
		if (loadedLibraries.contains(name))
			return "";
		loadedLibraries.add(name);

		ParserResult library;
		try {
			library = findLibrary(name);
		} catch (IOException e) {
			throw new ParseCancellationException("Unable to read library " + name + ": " + e + '\n');
		}
		String file = libraryFile;
		if (!(library.ast() instanceof crmlParser.DefinitionContext))
			throw new ParseCancellationException("Unable to parse library " + name + " in " + file + '\n');
		crmlParser.DefinitionContext def = (crmlParser.DefinitionContext) library.ast();

		StringBuffer buffer = new StringBuffer();
		buffer.append(loadDependencies(def.dependency()));
		for (Element_defContext e : def.element_def()) {
			try {
				buffer.append(visit(e).toModelica());
			} catch (RuntimeException ex) {
				throw new ParseCancellationException("In library " + name + " (" + file + ":"
						+ e.getStart().getLine() + "): " + ex.getMessage(), ex);
			}
		}
		return buffer.toString();
	}

	/**
	 * The library name: the .crml file in the library path that defines it, else
	 * the library of that name shipped with the compiler (libraries/crml).
	 */
	private ParserResult findLibrary(String name) throws IOException {
		Pattern header = Pattern.compile("(^|\\s)library\\s+'?" + Pattern.quote(name) + "'?\\s+is\\b");
		for (Path dir : libraryPath) {
			if (!Files.isDirectory(dir))
				continue;
			List<Path> files = new ArrayList<Path>();
			// a directory stream also works for a model inside a jar (zip file system)
			try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.crml")) {
				for (Path f : stream)
					files.add(f);
			}
			Collections.sort(files);
			for (Path f : files) {
				if (header.matcher(new String(Files.readAllBytes(f), StandardCharsets.UTF_8)).find()) {
					libraryFile = f.toString();
					return new Parser().parse(f);
				}
			}
		}
		InputStream shipped = crmlVisitorImpl.class.getResourceAsStream("/crml/libraries/" + name + ".crml");
		if (shipped != null) {
			try (InputStream in = shipped) {
				ByteArrayOutputStream text = new ByteArrayOutputStream();
				byte[] buffer = new byte[8192];
				for (int n; (n = in.read(buffer)) > 0;)
					text.write(buffer, 0, n);
				libraryFile = name + ".crml (shipped with the compiler)";
				return new Parser().parse(new String(text.toByteArray(), StandardCharsets.UTF_8));
			}
		}
		throw new ParseCancellationException("Library " + name + " not found in the library path " + libraryPath
				+ " (use --library-path) nor in the libraries of the compiler\n");
	}

	@Override
	public Value visitElement_def(crmlParser.Element_defContext ctx) {

		// the element is a definition
		if (ctx.var_def() != null)
			return visit(ctx.var_def());

		// the element is a template
		if (ctx.template() != null)
			return visit(ctx.template());

		// the element is an operator
		if (ctx.operator() != null)
			return visit(ctx.operator());

		// the element is a class definition
		if (ctx.class_def() != null)
			return visit(ctx.class_def());

		// the element is a type definition
		if (ctx.type_def() != null)
			return visit(ctx.type_def());

		// the element is a category
		if (ctx.category() != null)
			return visit(ctx.category());

		// the element is a parameter or an external variable
		if (ctx.uninstantiated_def() != null)
			return visit(ctx.uninstantiated_def());

		// TODO sets, comments

		throw new ParseCancellationException("Unable to translate in element_def : " + ctx.getText() + '\n');
	}

	@Override
	public Value visitUninstantiated_def(crmlParser.Uninstantiated_defContext ctx) {

		String var_type = "", var_modelica_type = "";
		String var_name;
		StringBuffer var_names = new StringBuffer();
		String var_prefix;

		Boolean isSet = null;

		if (ctx.static_qualifier().getText().contentEquals("parameter"))
			var_prefix = "parameter ";
		else {
			var_prefix = "";

		}

		if (ctx.type() != null) {
			// convert the type if it is a built in
			if (ctx.type().builtin_type() != null) {
				var_type = ctx.type().builtin_type().getText();
				var_modelica_type = types_mapping.get(var_type);
			}

			else {
				var_type = ctx.type().id().getText();
				var_modelica_type = var_type;
			}
			isSet = (ctx.type().empty_set() != null);
			if (isSet)
				var_modelica_type += " [:] ";
		}

		// TODO translate structure types
		else if (ctx.structure_type() != null)
			throw new ParseCancellationException(
					"need to implement structure type translation : " + ctx.getText() + '\n');

		int i = 0;
		for (IdContext e : ctx.id()) {
			var_name = e.getText();
			var_names.append(var_name);

			variableTable.putVariable(var_name, var_type, isSet, prefix);
			variableTable.putlocalVariable(var_name, var_type, isSet);

			i++;
			if (i < ctx.id().size())
				var_names.append(" ,");

		}

		return new Value(var_prefix + var_modelica_type + " " + var_names + ";\n", var_type);

	}

	@Override
	public Value visitCategory(crmlParser.CategoryContext ctx) {
		HashMap<String, String> ctg_pairs = new HashMap<>();
		// TOFIX check that operators being mapped actually exist
		for (Category_pairContext i : ctx.category_pair()) {
			ctg_pairs.put(i.op(0).getText(), i.op(1).getText());
			System.out.println(i.op(0).getText() + " : " + i.op(1).getText() + "\n");
		}
		category_map.addCategory(ctx.id().getText(), ctg_pairs);
		System.err.println("Added category " + ctx.id().getText() + "\n");

		return new Value("", "Category");
	}

	@Override
	public Value visitClass_def(crmlParser.Class_defContext ctx) {
		StringBuffer buffer = new StringBuffer();
		Value val;

		String prefixTemp = prefix;

		if (prefix != "")
			prefix += ".";

		prefix += ctx.id(0).getText();

		class_names.add(ctx.id(0).getText());

		String classPrefix = "";
		if (ctx.class_prefix() != null) {
			classPrefix = ctx.class_prefix().getText() + " ";
		}

		// the blocks of the class expressions belong to the class model
		StringBuffer store_localFunctionCalls = localFunctionCalls;
		localFunctionCalls = new StringBuffer();

		buffer.append(classPrefix + "model " + ctx.id(0).getText());

		if (ctx.class_var_def() != null)// parse class variables
			buffer.append("\n");
		for (Class_var_defContext e : ctx.class_var_def()) {
			val = visitClass_var_def(e);

			buffer.append(val.toModelica());
		}
		buffer.append(localFunctionCalls);
		localFunctionCalls = store_localFunctionCalls;

		if (ctx.type() != null) {
			buffer.append(" extends " + ctx.type().getText());

			// TODO translate class parameters
			if (ctx.class_params() != null)
				throw new ParseCancellationException("class parameters not implemented yet");

			buffer.append(";\n");
		}
		buffer.append("end " + ctx.id(0).getText() + "; \n");

		prefix = prefixTemp;
		variableTable.cleanLocalVariables();

		return new Value(buffer.toString(), "Class_Definition");
	}

	@Override
	public Value visitClass_var_def(Class_var_defContext ctx) {

		Value value = null;

		if (ctx.var_def() != null)
			value = visit(ctx.var_def());
		else if (ctx.uninstantiated_def() != null)
			value = visit(ctx.uninstantiated_def());

		else
			// TODO translate class qualifier
			// TODO translate alias, comment, forbid
			throw new ParseCancellationException("unable to translate class: " + ctx.var_def().getText() + '\n');

		return value;
	}

	@Override
	public Value visitType_def(crmlParser.Type_defContext ctx) {
		Value value = null;

		String SIUnit = null;
		String userUnit = null;
		Double rate = 1.0;
		Double offset = 0.0;
		Double u = null;

		String parent = null;
		String name = null;
		String alias = null;

		Integer rateIndex = null;

		for (int i = 0; i < ctx.type_param().size(); ++i) {
			value = visitType_param(ctx.type_param(i));
			switch (value.type) {
				case "SIUnit":
					SIUnit = value.getValue();
					break;
				case "userUnit":
					userUnit = value.getValue();
					break;
				case "rate":
					rate = Double.parseDouble(value.getValue());
					rateIndex = i;
					break;
				case "offset":
					offset = Double.parseDouble(value.getValue());
					break;
				case "u":
					u = Double.parseDouble(value.getValue());
					break;
			}
		}

		name = ctx.id(0).getText();
		parent = ctx.id(1).getText();

		if (ctx.type_alias() != null) {
			if (ctx.class_prefix() != null && ctx.class_prefix().getText().equals("partial")) {
				String errorMessage = "Type '" + Utilities.blue(name) + "' is partial and cannot have an alias";
				ArrayList<Range> ranges = new ArrayList<Range>();
				ranges.add(getRange(ctx.class_prefix().getStart(), ctx.class_prefix().getStop()));
				ranges.add(getRange(ctx.type_alias().getStart(), ctx.type_alias().getStop()));
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, ranges);
			}
			else if (ctx.type_alias().prefix == null) {
				String errorMessage = "Prefix '" + Utilities.blue("alias") + "' missing from alias definition";
				Range range = getRange(ctx.type_alias().getStart(), ctx.type_alias().getStop());
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
			}
			else if (ctx.type_alias().alias() == null) {
				String errorMessage = "Missing alias (e.g. '" + Utilities.blue("alias [s]") + "') in alias definition";
				Range range = getRange(ctx.type_alias().getStart(), ctx.type_alias().getStop());
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
			}
			else {
				alias = ctx.type_alias().alias().getText();
				throwIfAliasBracketMissing(ctx.type_alias().alias());
			}
		}

		if (!parent.equals("Quantity") && !this.user_types.containsKey(parent)) {
			String errorMessage = "Type '" + Utilities.blue(name) + "' declared before parent type '" + Utilities.blue(parent) + "'";
			ArrayList<Range> ranges = new ArrayList<Range>();
			ranges.add(getRange(ctx.id(0).getStart(), ctx.id(0).getStop()));
			ranges.add(getRange(ctx.id(1).getStart(), ctx.id(1).getStop()));
			Utilities.throwCompilerError(ctx.getStart(), errorMessage, ranges);
		}

		if (rate != null && rate == 0) {
			String errorMessage = "Rate for type '" + Utilities.blue(name) + "' was set to zero which is not allowed";
			Range range = getRange(ctx.type_param(rateIndex).getStart(), ctx.type_param(rateIndex).getStop());
			Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
		}

		if (SIUnit == null) {
			if (parent.equals("Quantity")) {
				String errorMessage = "Type '" + Utilities.blue(name) + "' has no parent and no SIUnit defined";
				Range range = getRange(ctx.type_param(0).getStart(), ctx.type_param(ctx.type_param().size() - 1).getStop());
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
			}
			SIUnit = this.user_types.get(parent).SIUnit;
		}

		Boolean uniqueTypeName = true;
		Boolean isPartial = ctx.class_prefix() != null && ctx.class_prefix().getText().equals("partial");
		UserType newType = new UserType(SIUnit, userUnit, rate, offset, u, parent, alias, isPartial, ctx);
		if (this.user_types.containsKey(name)) {
			if(!newType.equals(this.user_types.get(name))) {
				String errorMessage = "Non-matching definition of type '" + Utilities.blue(name) + "'";

				crmlParser.Type_defContext prevDef = this.user_types.get(this.alias_to_user_type.get(alias)).source;

				String prevDefinedMessage = "'" + Utilities.cyan(name) + "' previously defined here";
				Utilities.throwCompilerErrorWithNote(ctx.getStart(), errorMessage, prevDef.getStart(), prevDefinedMessage);
			}
			uniqueTypeName = false;
		}

		this.user_types.put(name, newType);

		if (alias != null) {
			if (uniqueTypeName && this.alias_to_user_type.containsKey(alias)) {
				String errorMessage = "Redefinition of alias '" + Utilities.blue(alias) + "'";
				crmlParser.AliasContext actx = ctx.type_alias().alias();
				Range range = getRange(actx.getStart(), actx.getStop());

				crmlParser.Type_defContext prevDef = this.user_types.get(this.alias_to_user_type.get(alias)).source;

				String prevDefinedMessage = "'" + Utilities.cyan(alias) + "' previously defined here";


				crmlParser.AliasContext pactx = prevDef.type_alias().alias();
				Range noteRange = getRange(pactx.getStart(), pactx.getStop());

				Utilities.throwCompilerErrorWithNote(ctx.getStart(), errorMessage, range, prevDef.getStart(), prevDefinedMessage, noteRange);
			}
			this.alias_to_user_type.put(alias, name);
		}

		if (isPartial)
			return new Value("", "PartialType_Definition");

		return new Value("type " + name + " = Real(final quantity=" + newType.SIUnit + ", final unit=" + newType.userUnit + ", displayUnit=" + newType.userUnit + ");\n", "Type_Definition");
	}

	@Override
	public Value visitType_param(crmlParser.Type_paramContext ctx) {
		String key = "";
		String value = "";
		if (ctx.string() != null) {
			key = ctx.type_param_string_prefix().getText();
			value = ctx.string().getText();
		}
		else if (ctx.number() != null) {
			key = ctx.type_param_number_prefix().getText();
			value = ctx.number().getText();
		}
		return new Value(value, key);
	}

	@Override
	public Value visitOperator(crmlParser.OperatorContext ctx) {
		StringBuffer definition = new StringBuffer("model ");
		StringBuffer modelName = new StringBuffer("'");

		StringBuffer store_localFunctionCalls = new StringBuffer(localFunctionCalls);

		localFunctionCalls = new StringBuffer();

		// generate function name
		for (User_keywordContext k : ctx.operator_def().user_keyword()) {

			String s = k.getText().replace("'", "");
			modelName.append(s);
		}
		modelName.append("'");
		definition.append(modelName);
		definition.append("\n");

		String bType = types_mapping.get(ctx.type().getText());
		if (bType == null)
			bType = ctx.type().getText();

		// keep a list of operator signatures for typing calls
		Signature sig = new Signature();
		sig.return_type = ctx.type().getText();
		sig.return_name = "out";
		sig.function_name = modelName.toString();
		String mtype = bType;

		definition.append(output_prefix + bType + " out; \n");

		// generate variables
		int i = 0;
		for (IdContext v : ctx.operator_def().id()) {
			String type = ctx.operator_def().type().get(i).getText();
			mtype = types_mapping.get(type);
			if (mtype == null)
				mtype = type;
			definition.append(input_prefix + mtype + " " + v.getText() + ";\n");

			// TODO fix set support
			variableTable.putlocalVariable(v.getText(), type, false);

			sig.variable_names.add(v.getText());
			sig.variable_types.add(mtype);
			i++;
		}

		// check for Category
		if (ctx.operator_def().apply_category() != null)
			if (category_map.getCategory(ctx.operator_def().apply_category().id().getText()) != null)
				sig.setCategory(ctx.operator_def().apply_category().id().getText());
			else
				throw new ParseCancellationException(
						"Undefined Category " + ctx.operator_def().apply_category().id().getText());

		user_operators.put(modelName.toString(), sig);

		// A FORM-L operator with a block in the CRML library: its calls instantiate
		// that block, so the definition is not translated (see FormLNativeOperators).
		if (FormLNativeOperators.get(modelName.toString()) != null) {
			variableTable.cleanLocalVariables();
			localFunctionCalls = store_localFunctionCalls;
			current_category = null;
			return new Value("", "Operator");
		}

		// append body
		Value exp = visit(ctx.operator_def().exp());
		definition.append(localFunctionCalls + "\n");
		definition.append("equation \n out =" + exp.toModelica() + ";\n");
		definition.append("end ");
		definition.append(modelName);
		definition.append(";\n");

		// get rid of all local variables
		variableTable.cleanLocalVariables();

		// restore local function calls
		localFunctionCalls = store_localFunctionCalls;

		// restore category
		current_category = null;

		return new Value(definition.toString(), "Operator");
	}

	@Override
	public Value visitTemplate(crmlParser.TemplateContext ctx) {

		StringBuffer definition = new StringBuffer("model ");
		StringBuffer modelName = new StringBuffer("'");

		StringBuffer store_localFunctionCalls = new StringBuffer(localFunctionCalls);

		localFunctionCalls = new StringBuffer();

		// generate function name
		for (User_keywordContext k : ctx.user_keyword()) {
			String s = k.getText().replace("'", "");
			modelName.append(s);

		}
		modelName.append("'");
		definition.append(modelName);
		definition.append("\n");

		String bType = types_mapping.get("Boolean");

		// keep a list of operator signatures for typing calls
		Signature sig = new Signature();
		sig.return_type = "Boolean";
		sig.return_name = "out";
		sig.function_name = modelName.toString();

		// generate variables
		for (IdContext v : ctx.id()) {
			definition.append(input_prefix + bType + " " + v.getText() + ";\n");

			// TODO fix sets
			variableTable.putlocalVariable(v.getText(), "Boolean", false);

			sig.variable_names.add(v.getText());
			sig.variable_types.add(bType);
		}

		user_operators.put(modelName.toString(), sig);

		definition.append(output_prefix + bType + " out; \n");

		// append body
		Value exp = visit(ctx.exp());
		definition.append(localFunctionCalls + "\n");
		definition.append("equation \n out =" + exp.toModelica() + ";\n");
		definition.append("end ");
		definition.append(modelName);
		definition.append(";\n");

		// get rid of all local variables
		variableTable.cleanLocalVariables();

		// restore local function calls
		localFunctionCalls = store_localFunctionCalls;

		return new Value(definition.toString(), "Template");
	}

	@Override
	public Value visitVar_def(crmlParser.Var_defContext ctx) {
		String var_t, mapped_t = null;
		StringBuffer buffer = new StringBuffer();
		Value v = null;
		String alias = null;
		AliasContext aliasCtx = null;
		Boolean isSet = (ctx.type().empty_set() != null);

		// the element type, without the set marker {} of a set declaration
		var_t = ctx.type().builtin_type() != null ? ctx.type().builtin_type().getText() : ctx.type().id().getText();

		if (types_mapping.containsKey(var_t))
			mapped_t = types_mapping.get(var_t);
		else {
			// a class is a type as well: Req_flow r(flow = flow1)
			if (this.user_types.get(var_t) == null && !class_names.contains(var_t) && !isSet) {
				String errorMessage = "Type declaration '" + Utilities.blue(var_t) + "' has not been defined";
				Range range = getRange(ctx.type().getStart(), ctx.type().getStop());
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
			}
			mapped_t = var_t;
		}

		// an external set keeps its element type, it is declared as an array below
		if (isSet && ctx.is_external == null)
			mapped_t += " [:] ";

		if (ctx.exp() != null) {
			v = visit(ctx.exp());
		}

		if (v != null && v.aliasInfo != null && v.aliasInfo.alias != null) {
			alias = v.aliasInfo.alias;
			aliasCtx = v.aliasInfo.context;
		}
		else if (ctx.is_external != null && ctx.alias() != null) {
			alias = ctx.alias().getText();
			aliasCtx = ctx.alias();
		}

		if (alias != null) {
			throwIfAliasBracketMissing(aliasCtx);
			if (!this.alias_to_user_type.containsKey(alias)) {
				String errorMessage = "Type with alias '" + Utilities.blue(alias) + "' has not been defined";
				Range range = getRange(aliasCtx.getStart(), aliasCtx.getStop());
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
			}
			else if (this.types_mapping.containsKey(var_t)) {
				String errorMessage = "Built-in type '" + Utilities.blue(var_t)
									+ "' cannot be used in conjunction with user type '"
									+ Utilities.blue(alias) + "'";

				ArrayList<Range> ranges = new ArrayList<Range>();
				ranges.add(getRange(ctx.type().getStart(), ctx.type().getStop()));
				ranges.add(getRange(aliasCtx.getStart(), aliasCtx.getStop()));
				Utilities.throwCompilerError(ctx.getStart(), errorMessage, ranges);
			}
			else if (v != null && this.user_types.containsKey(mapped_t) && !(mapped_t.equals(this.alias_to_user_type.get(alias)))) {
				Boolean couldConvert;
				if (this.user_types.get(mapped_t).isPartial) {
					couldConvert = this.user_types.get(mapped_t).SIUnit.equals(this.user_types.get(this.alias_to_user_type.get(alias)).SIUnit);
					if (couldConvert)
						mapped_t = this.alias_to_user_type.get(alias);
				}
				else
					couldConvert = convertValue(v, this.alias_to_user_type.get(alias), mapped_t);
				if (!couldConvert) {
					String error_message = "Type' " + Utilities.blue(mapped_t + " (" + this.user_types.get(mapped_t).SIUnit + ")")
											+ "' and alias '"
											+ Utilities.blue(alias + " (" + this.user_types.get(this.alias_to_user_type.get(alias)).SIUnit + ")") + "' do not share SIUnit";
					ArrayList<Range> ranges = new ArrayList<Range>();
					ranges.add(getRange(ctx.type().getStart(), ctx.type().getStop()));

					ranges.add(v.aliasInfo.range);

					Utilities.throwCompilerError(ctx.getStart(), error_message, ranges);
				}
			}
			else {
				mapped_t = this.alias_to_user_type.get(alias);
			}
		}
		else if (this.user_types.containsKey(mapped_t) && this.user_types.get(mapped_t).isPartial) {
			String errorMessage = "Cannot instantiate partial type '" + Utilities.blue(mapped_t) + "'";
			Range range = getRange(ctx.type().getStart(), ctx.type().getStop());
			Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
		}
		else if (v != null && v.type.contains("SIUnit:")) {
			String SIUnit = v.type.substring(v.type.indexOf("SIUnit:") + 7);
			convertFromSIUnit(v, SIUnit, mapped_t, ctx.getStart(),
				ctx.exp().getStart(), ctx.exp().getStop(), ctx.type().getStart(), ctx.type().getStop());
		}

		// a set is registered with its element type, so that the members of its elements are found
		if (this.types_mapping.containsValue(mapped_t) || (isSet && ctx.is_external == null)) {
			variableTable.putVariable(ctx.id().getText(), var_t, isSet, prefix);
			variableTable.putlocalVariable(ctx.id().getText(), var_t, isSet);
		} else {
			variableTable.putVariable(ctx.id().getText(), mapped_t, isSet, prefix);
			variableTable.putlocalVariable(ctx.id().getText(), mapped_t, isSet);
		}

		// a class instance has no value: Req_flow r(flow = flow1)
		if (ctx.is_external == null && v != null)
			var_to_val.put(ctx.id().getText(), v.getValue());

		String name = ctx.id().getText();
		if (isSet && ctx.is_external != null) {
			// An external set is filled by the set binding of a verification configuration:
			// the number of elements is a parameter and each element is an array element.
			String sizeName = name + "_n";
			buffer.append("parameter Integer " + sizeName + "(min = 0) = 0 \"Number of elements of external set "
					+ name + "\";\n");
			buffer.append(mapped_t + " " + name + "[" + sizeName + "]");
		} else {
			buffer.append(mapped_t + " ");
			buffer.append(name);
		}

		if (saveExtrnal && ctx.is_external != null)
			external_variables.add(mapped_t + (isSet ? "[:]" : "") + " " + name + "\n");

		// an instance of a class with bindings of its variables: Req_flow r(flow = flow1)
		if (ctx.arg_list() != null)
			buffer.append(translateArgList(ctx.arg_list()));

		if (v != null) {
			if (v.isTimeLocator() && !isSet) {
				// periods of a FORM-L time locator: the variable names the block output
				timeLocators.put(ctx.id().getText(), v.toModelica());
				return new Value("", "Definition");
			}
			if (!v.type.equals("new")) // check that it is not a constructor
				buffer.append(" = " + v.toModelica());
		}
		buffer.append(";\n");

		return new Value(buffer.toString(), "Definition");
	}

	/** The Modelica modifiers of the bindings (id = exp, ...) of a class instance. */
	private String translateArgList(crmlParser.Arg_listContext ctx) {
		StringBuffer modifiers = new StringBuffer("(");
		String name = null;
		for (org.antlr.v4.runtime.tree.ParseTree child : ctx.children) {
			if (child instanceof IdContext)
				name = child.getText();
			else if (child instanceof crmlParser.Arg_listContext || child instanceof ExpContext) {
				if (modifiers.length() > 1)
					modifiers.append(", ");
				if (child instanceof crmlParser.Arg_listContext)
					modifiers.append(name + translateArgList((crmlParser.Arg_listContext) child));
				else
					modifiers.append(name + " = " + visit(child).toModelica());
			}
		}
		return modifiers.append(")").toString();
	}

	@Override
	public Value visitExp(crmlParser.ExpContext ctx) {
		Value right, left;

		// if the expression is a constructor
		if (ctx.constructor() != null)
			return visit(ctx.constructor());

		// if the expression is a constant
		if (ctx.constant() != null)
			return visit(ctx.constant());

		// if the expression is a variable
		if (ctx.id() != null)
			return visit(ctx.id());

		// if the expression is a componenent reference
		if (ctx.crml_component_reference() != null) {
			VariableData.VariableType v_type = variableTable.getVariableInfo(ctx.crml_component_reference().getText());
			if (v_type != null)
				return new Value(ctx.getText(), v_type.type, v_type.isSet, v_type.setPath);
			else
				throw new ParseCancellationException(
						"unable to get variable type : " + ctx.crml_component_reference().getText() + '\n');
		}

		// if expression is an if-then-else
		if (ctx.if_exp() != null)
			return visit(ctx.if_exp());

		// if the expression is a built in operator
		if (ctx.builtin_op() != null) {
			String op = null;

			if (current_category != null) // we check if we should apply the category
				op = category_map.getCategory(current_category).get(ctx.builtin_op().getText());
			if (op == null)
				op = ctx.builtin_op().getText();

			System.out.println(
					"Category: " + current_category + " og_op : " + ctx.builtin_op().getText() + " og_op : " + op);

			if (ctx.binary != null) {

				// check for iterators
				if (ctx.left.iterator() != null || ctx.right.iterator() != null) {
					throw new ParseCancellationException("iterators need to be implemented");

				}
				left = visit(ctx.left);
				right = visit(ctx.right);
				try {
					Value result = apply_binary_op(op, left, right);
					if (result.type.contains("implicitConversion:")) {
						String warningMessage = "Operation implicitly converts '"
											  + Utilities.blue(left.type + " (" + this.user_types.get(left.type).alias + ")")
											  + "' and '"
											  + Utilities.blue(right.type + " (" + this.user_types.get(right.type).alias + ")")
											  + "' to their shared SIUnit '" + Utilities.blue(this.user_types.get(left.type).SIUnit) + "'";

						ArrayList<Range> ranges = new ArrayList<Range>();
						ranges.add(getRange(ctx.left.getStart(), ctx.left.getStop()));
						ranges.add(getRange(ctx.right.getStart(), ctx.right.getStop()));

						Range range = getRange(ctx.left.getStart(), ctx.right.getStop());

						Utilities.reportCompilerWarning(ctx.getStart(), warningMessage, range);
					}
					return result;
				} catch (CRMLTranslationException.SIUnitMismatchException e) {
					String errorMessagge = "Incompatible SIUnits on operation, '"
											+ Utilities.blue(left.type + " (" + this.user_types.get(left.type).SIUnit + ")")
											+ "' vs '"
											+ Utilities.blue(right.type + " (" + this.user_types.get(right.type).SIUnit + ")") + "'";
					Range range = getRange(ctx.left.getStart(), ctx.right.getStop());
					Utilities.throwCompilerError(ctx.getStart(), errorMessagge, range);
				} catch (CRMLTranslationException.InvalidUserTypeOpException e) {
					String errorMessage = "Invalid operation on user types (supported operations are + -)";
					Range range = getRange(ctx.builtin_op().getStart(), ctx.builtin_op().getStop());
					Utilities.throwCompilerError(ctx.getStart(), errorMessage, range);
				}
			} else if (ctx.lunary != null) {
				left = visit(ctx.left);
				Value result = apply_lunary_op(op, left);
				return result;
			}
		}
		if (ctx.runary != null) {
			String op = null;
			if (current_category != null) // we check if we should apply the category
				op = category_map.getCategory(current_category).get(ctx.runary.getText());
			if (op == null)
				op = ctx.runary.getText();

			System.out.println("Category: " + current_category + " og_op : " + ctx.runary.getText() + " og_op : " + op);
			right = visit(ctx.right);
			Value result = apply_runary_op(op, right);
			return result;
		}

		// if the expression is in parenthesis
		if (ctx.sub_exp() != null) {
			ExpContext exp = ctx.sub_exp().exp();
			AliasContext aliasCtx = ctx.sub_exp().alias();
			Value v = visit(exp);
			v.setAliasInfo(aliasCtx);
			if (aliasCtx != null && v.type.contains("SIUnit:")) {
				throwIfAliasBracketMissing(aliasCtx);
				String SIUnit = v.type.substring(v.type.indexOf("SIUnit:") + 7);
				String userTypeName = this.alias_to_user_type.get(aliasCtx.getText());
				convertFromSIUnit(v, SIUnit, userTypeName, ctx.getStart(),
					exp.getStart(), exp.getStop(), aliasCtx.getStart(), aliasCtx.getStop());
				v.type = userTypeName;
			}
			return v;
		}

		if (ctx.period_op() != null)
			return visit(ctx.period_op());

		// if the expression is a user defined call
		if (ctx.user_keyword() != null) {
			List<crmlParser.ExpContext> args = new ArrayList<>();

			// put together user operator name
			UserOperatorCall uc = reconstructUserOperator(ctx, "", args);

			String op = null;
			if (current_category != null) // we check if we should apply the category
				op = category_map.getCategory(current_category).get("'" + uc.name + "'");
			if (op == null)
				op = "'" + uc.name + "'";

			String s = "";

			Signature sig = user_operators.get(op);

			if (sig == null)
				throw new ParseCancellationException("no definition found : " + ctx.getText() + '\n');

			FormLNativeOperators.NativeOperator nativeOp = FormLNativeOperators.get(op);
			if (nativeOp != null)
				return apply_native_operator(op, nativeOp, uc.args);

			int i = 0;

			// check for array iterators
			Value v = null;

			Boolean foundIterator = false;
			for (ExpContext e : uc.args) {
				if (e.iterator() != null && ((sig.variable_is_set == null) || !sig.variable_is_set.get(i))) {
					// flatten iterator
					foundIterator = true;
					// v = new Value (e.id().getText(), sig.return_type, true);

					System.out.println("FOUND iterator " + e.getText().replace(".element", ""));


					v = apply_period_iterator_op(sig, e.getText().replace(".element", ""), i, uc.args);

				}
				i++;
			}
			if (foundIterator)
				return v; // FIXME type checking

			for (ExpContext e : uc.args) {
				s += e.getText().toString() + " ";
			}

			System.out.println("Applying operator: " + uc.name + " " + s + "\n");

			return apply_user_operator(op, uc.args);
		}

		// expression is a tick
		if (ctx.tick() != null) {
			Value cl = visit(ctx.tick().id());
			return apply_lunary_op("tick", cl);
		}

		// expression is an object set

		if (ctx.set_def() != null)
			return visit(ctx.set_def());

		// if expression is integrate
		if (ctx.integrate() != null) {
			Value val = visit(ctx.integrate().exp(0));
			Value on = visit(ctx.integrate().exp(1));

			return apply_binary_op("integrate", val, on);
		}

		throw new ParseCancellationException("unable to parse expression : " + ctx.getText() + '\n');
	}

	private UserOperatorCall reconstructUserOperator(ExpContext ctx, String string, List<ExpContext> args) {
		if (ctx.user_keyword() != null)// is part of the user operator
			if (ctx.ubinary != null) {// binary operator
				UserOperatorCall left, right;
				left = reconstructUserOperator(ctx.left, "", args);
				right = reconstructUserOperator(ctx.right, "", args);
				return new UserOperatorCall(left.name + ctx.user_keyword().getText().replace("'", "") + right.name,
						args);
			} else {
				return reconstructUserOperator(ctx.exp(0), string + ctx.user_keyword().getText().replace("'", ""),
						args);
			}

		args.add(0, ctx);
		return new UserOperatorCall(string, args);
	}

	@Override
	// FIXME proper sets typing
	public Value visitSet_def(crmlParser.Set_defContext ctx) {
		if (ctx.empty_set() != null)
			return new Value(new ArrayList<Value>(), "{}", true);
		List<Value> values = new ArrayList<Value>();
		String type = "{}";
		for (int i = 0; i < ctx.exp().size(); i++) {
			Value v = visit(ctx.exp(i));
			type = v.type;
			values.add(v);
		}
		return new Value(values, type, true);
	}

	@Override
	public Value visitPeriod_op(crmlParser.Period_opContext ctx) {

		Value left = visit(ctx.exp(0));
		Value right = visit(ctx.exp(1));

		Boolean lborder = (ctx.lb.getText().equals("["));
		Boolean rborder = (ctx.rb.getText().equals("]"));

		String varName = "p" + counter++;

		String periodType = types_mapping.get("Period");

		String code = periodType + " " + varName +
				"(isLeftBoundaryIncluded=" + lborder.toString() +
				", isRightBoundaryIncluded=" + rborder.toString() +
				", start_event=" + left.toModelica() +
				", close_event=" + right.toModelica() + ");\n";

		localFunctionCalls.append(code);

		localFunctionCalls.append("CRMLtoModelica.Types.CRMLPeriod_build " + varName + "_init(P =" + varName + ");\n");

		return new Value(varName, "Period", false);
	}

	@Override
	public Value visitId(crmlParser.IdContext ctx) {
		String timeLocator = timeLocators.get(ctx.getText());
		if (timeLocator != null)
			return new Value(timeLocator, "Periods").asTimeLocator();

		VariableData.VariableType v_type = variableTable.getVariableInfo(ctx.getText());
		if (v_type != null)
			return new Value(ctx.getText(), v_type.type, v_type.isSet, v_type.setPath);

		else
			throw new ParseCancellationException(
					"unable to get variable type : " + ctx.getText() + '\n');
	}

	@Override
	public Value visitConstructor(crmlParser.ConstructorContext ctx) {

		if (ctx.type().getText().equals("Clock")) { // Clock constructor
			String varName = "c" + counter++;
			String clockType = types_mapping.get("Clock");

			// TODO add return type checking
			Value v = visit(ctx.exp());

			localFunctionCalls.append(clockType + " " + varName + "(b=" + v.toModelica() + ");\n");
			localFunctionCalls
					.append("CRMLtoModelica.Types.CRMLClock_build " + varName + "_init(clock =" + varName + ");\n");
			return new Value(varName, "Clock");
		}

		// if the constructor is for Periods
		if (ctx.type().getText().equals("Periods")) {
			String periodsType = types_mapping.get("Periods");
			String varName = "P" + counter++;
			crmlParser.Period_opContext period = ctx.exp().period_op();
			Value left = visit(period.exp(0));
			Value right = visit(period.exp(1));

			Boolean lborder = (period.lb.getText().equals("["));
			Boolean rborder = (period.rb.getText().equals("]"));

			String code = periodsType + " " + varName +
					"(isLeftBoundaryIncluded=" + lborder.toString() +
					", isRightBoundaryIncluded=" + rborder.toString() +
					", start_event=" + left.toModelica() +
					", close_event=" + right.toModelica() + ");\n";

			localFunctionCalls.append(code);
			localFunctionCalls
					.append("CRMLtoModelica.Types.CRMLPeriods_build " + varName + "_init(P =" + varName + ");\n");

			return new Value(varName, "Periods");
		}

		// Constructor for events
		if (ctx.type().getText().equals("Event")) {

			String eventType = types_mapping.get("Event");
			String e = "e" + counter++;
			Value v = visit(ctx.exp());

			localFunctionCalls.append(eventType + " " + e + "(b=" + v.toModelica() + ");\n");
			localFunctionCalls.append("CRMLtoModelica.Types.CRMLEvent_build " + e + "_init(E =" + e + ");\n");

			return new Value(e, eventType);
		}

		// Constructor with no expression - translates to nothing in Modelica

		if (ctx.exp() == null && ctx.arg_list()==null)
			return new Value("", "new");

		if(ctx.arg_list() != null)
			throw new CRMLTranslationException("Translation of constructor with argument list is not implemented.");
		
		if(ctx.exp() != null){
			// Constructor with expression - call corresponding function
			Value exp_val = visit(ctx.exp());
			Value result = apply_lunary_op(ctx.type().getText(), exp_val);
			return result;
		}
		throw new IllegalStateException("Unreachable state. Function must return with with empty, exp, or arg_list.");
	}

	/**
	 * @Override
	 *           public Value
	 *           visitComponent_reference(crmlParser.Component_referenceContext ctx)
	 *           {
	 *           // TODO fix component references
	 * 
	 *           throw new ParseCancellationException("component references not
	 *           implemented yet : " + ctx.toStringTree() + '\n');
	 *           }
	 */

	@Override
	public Value visitIf_exp(crmlParser.If_expContext ctx) {

		Value value_if, value_then, value_else;

		value_if = visit(ctx.if_e);

		value_then = visit(ctx.then_e);

		if (ctx.else_e != null) {
			value_else = visit(ctx.else_e);

			return new Value(" if (" + value_if.toModelica() + "== CRMLtoModelica.Types.Boolean4.true4) then "
					+ value_then.toModelica() + " else " + value_else.toModelica(),
					value_then.type);

		}
		return new Value(" if " + value_if.toModelica() + " then "
				+ value_then.toModelica(),
				value_then.type);
	}

	private Value apply_user_operator(String op, List<ExpContext> exp) {
		String previous_category = null;
		// check if the operator is defined
		// System.out.println("APPLYING OPERATOR " + op + "\n");
		Signature sign = user_operators.get(op);
		if (sign == null)
			throw new ParseCancellationException("User operator undefined : " + op + "\n");

		if (sign.getCategory() != null) {
			previous_category = current_category;
			current_category = sign.getCategory();
		}
		String name = op.substring(0, op.length() - 1).replace(".", "_") + counter + '\'';

		String res = "";

		for (int i = 0; i < exp.size(); i++) {
			ExpContext e = exp.get(i);
			Value operand = visit(e);
			res += sign.variable_names.get(exp.size() - i - 1) + "=" + operand.toModelica();
			if (i < exp.size() - 1)
				res += ", ";
		}
		res = sign.function_name + " " + name + "(" + res + ");\n";

		localFunctionCalls.append(res);
		counter++;

		current_category = previous_category; // restore
		return new Value(name + ".out", sign.return_type);

	}

	/**
	 * Translates a call of a FORM-L operator to an instance of its block in the
	 * CRML library.
	 *
	 * @param op   the operator name
	 * @param n    the block and its operands
	 * @param args the operands of the call, last operand first
	 */
	private Value apply_native_operator(String op, FormLNativeOperators.NativeOperator n, List<ExpContext> args) {
		if (args.size() != n.operands.size())
			throw new ParseCancellationException("Operator " + op + " takes " + n.operands.size()
					+ " operands, the call has " + args.size() + '\n');

		String simpleName = n.block.substring(n.block.lastIndexOf('.') + 1);
		String name = Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1) + counter++;

		StringBuffer modifiers = new StringBuffer();
		for (int i = 0; i < n.operands.size(); i++) {
			FormLNativeOperators.Operand operand = n.operands.get(i);
			ExpContext e = args.get(args.size() - i - 1);
			Value v = visit(e);
			String value;
			switch (operand.kind) {
				case BOOLEAN:
					checkOperandType(op, e, v, "Boolean");
					value = v.toModelica();
					break;
				case CLOCK:
					checkOperandType(op, e, v, "Clock");
					// the block input is the Boolean4 whose rising edges are the clock ticks
					value = v.toModelica() + ".b";
					break;
				case PERIODS:
					if (!v.isTimeLocator())
						throw new ParseCancellationException("Operator " + op + ": " + e.getText()
								+ " must be periods built by a FORM-L time locator ('during', 'from', 'after', ...)\n");
					value = v.toModelica();
					break;
				case INTEGER_PARAMETER:
					checkOperandType(op, e, v, "Integer");
					value = v.toModelica();
					break;
				case REAL_INPUT:
				case REAL_PARAMETER:
					if (!v.type.equals("Integer"))
						checkOperandType(op, e, v, "Real");
					value = v.toModelica();
					break;
				default:
					throw new IllegalStateException("Unknown operand kind " + operand.kind);
			}
			if (i > 0)
				modifiers.append(", ");
			modifiers.append(operand.port + " = " + value);
		}

		localFunctionCalls.append(n.block + " " + name + "(" + modifiers + ");\n");

		Value result = new Value(name + "." + n.output(), n.returnType);
		return n.returnType.equals("Periods") ? result.asTimeLocator() : result;
	}

	private void checkOperandType(String op, ExpContext e, Value v, String type) {
		if (!type.equals(v.type))
			throw new ParseCancellationException("Operator " + op + ": " + e.getText() + " has type " + v.type
					+ ", expected " + type + '\n');
	}

	private Value apply_runary_op(String op, Value right) {

		Signature op_t = OperatorMapping.is_defined(operators_map, op, right.type, right.isSet);

		if (op_t == null)
			throw new ParseCancellationException("Built in operator undefined : " + op + " on " + right.type + '\n');

		if (op_t.mtype == Signature.Type.OPERATOR) { // check if predefined operator maps to Modelica operator

			// special case if the return is boolean and needs to be wrapped in a CRML
			// boolean
			if (op_t.return_type.equals("Boolean"))
				return new Value("CRMLtoModelica.Functions.cvBooleanToBoolean4(" + op_t.function_name + " "
						+ right.toModelica() + ")", "Boolean");

			return new Value(op_t.function_name + " " + right.toModelica(), op_t.return_type);
		} else if (op_t.mtype == Signature.Type.FUNCTION) {
			return new Value(op_t.function_name + "(" + right.toModelica() + ")", op_t.return_type);

		}

		// operator translates to block instantiation
		String name = op_t.function_name.replace(".", "_") + counter;

		String res = op_t.function_name + " " + name + "(" + op_t.variable_names.get(0) + " = " + right.toModelica()
				+ ");\n";
		localFunctionCalls.append(res);
		counter++;

		return new Value(name + ".out", op_t.return_type, op_t.is_return_set);

	}

	private Value apply_lunary_op(String op, Value left) {
		System.out.println("OP DEBUG: " + op + "  " + left.type + " " + left.toModelica() + left.isSet);
		Signature op_t = OperatorMapping.is_defined(operators_map, op, left.type, left.isSet);

		if (op_t == null)
			throw new ParseCancellationException(
					"Built in operator undefined : " + op + " on " + left.type + " isSet " + left.isSet + '\n');

		if (op_t.mtype == Signature.Type.OPERATOR) { // check if predefined operator maps to Modelica operator

			// special case if the return is boolean and needs to be wrapped in a CRML
			// boolean
			if (op_t.return_type.equals("Boolean"))
				return new Value("CRMLtoModelica.Functions.cvBooleanToBoolean4(" + op_t.function_name + " "
						+ left.toModelica() + ")", "Boolean");

			return new Value(op_t.function_name + " " + left.toModelica(), op_t.return_type, op_t.is_return_set);
		} else if (op_t.mtype == Signature.Type.FUNCTION) {
			return new Value(op_t.function_name + "(" + " " + left.toModelica() + ")", op_t.return_type,
					op_t.is_return_set);

		}

		// operator translates to block instantiation
		String name = op_t.function_name.replace(".", "_") + counter;

		String res = op_t.function_name + " " + name + "(" + op_t.variable_names.get(0) + " = " + left.toModelica()
				+ ");\n";
		localFunctionCalls.append(res);
		counter++;

		return new Value(name + ".out", op_t.return_type, op_t.is_return_set);
	}

	private Value apply_period_iterator_op(Signature sig, String v_name, int arg_index, List<ExpContext> args) {

			// translates to block instantiation
		
			String name = sig.function_name.replace("\'", "") +"_iteraor"+counter++;
			String res = "model " + name + "\n";

			String f_name = sig.function_name.replace("'", "")+counter++;
			res += "CRMLtoModelica.Types.CRMLPeriods ps;\n";
			res+= types_mapping.get(sig.return_type)  + "[50] out;\n  ";
			res+= sig.function_name + "[50]" + f_name + ";\n"; 

			String val = " equation\n";
			val += "for i in 1:" +  "size(ps.period, 1)" +" loop\n";
			
			// APPLY operator
			String previous_category = null;
		
			// check if the operator is defined
			// System.out.println("APPLYING OPERATOR " + op + "\n");
			Signature sign = user_operators.get(sig.function_name);
		
			if (sign == null)
				throw new ParseCancellationException("User operator undefined : " + sig.function_name + "\n");

			if (sign.getCategory() != null) {
				previous_category = current_category;
				current_category = sign.getCategory();
			}

			String pass_args = "";

			for (int i = 0; i < args.size(); i++) {
				if(i==arg_index)
					val += f_name +"[i]."+ sign.variable_names.get(args.size() - i - 1)  + " = ps.period[i];\n";
				else{
				ExpContext e = args.get(i);
				Value operand = visit(e);
				res += types_mapping.get(operand.type) + " " + operand.toModelica() + ";\n";
				pass_args += sign.variable_names.get(args.size() - i - 1) + " =" + operand.toModelica() + ", ";
				val += f_name +"[i]."+ sign.variable_names.get(args.size() - i - 1) + " =" + operand.toModelica() + ";\n";
			}}
			current_category = previous_category; // restore

			res+=val;
			
			//res += "out[i]:=" + sig.function_name + "(" + args_modelica + ");\n";

			res += "end for;\n";

			res += "end " + name + ";\n";

			String var_n =  name +counter++;

			res += name + " " + var_n + "(" + pass_args + "ps="+ v_name +  ");\n";

			localFunctionCalls.append(res);
			counter++; 
			return new Value(var_n+".out", sig.return_type, true);
		}
		
		private Value apply_binary_op(String op, Value left, Value right) {
			// check if predefined operator maps to Modelica operator
			
			if (this.user_types.containsKey(left.type) && this.user_types.containsKey(right.type))
				return performOperationOnUserTypes(op, left.getValue(), left.type, right.getValue(), right.type);

			Signature op_t = OperatorMapping.is_defined(operators_map, op, left.type, right.type, left.isSet, right.isSet);
			
			if (op_t== null) 
				throw new ParseCancellationException("Built in operator undefined : " + op + " on " + left.type + " and " + right.type +'\n');
			
			if (op_t.mtype == Signature.Type.OPERATOR) { // check if predefined operator maps to Modelica operator
				
				// special case if the return is boolean and needs to be wrapped in a CRML boolean
				if (op_t.return_type.equals("Boolean"))
					return new Value ("CRMLtoModelica.Functions.cvBooleanToBoolean4(" + left.toModelica() + " " + op + " " + right.toModelica() + ")", "Boolean");
				
				return new Value (left.toModelica() + " " + op_t.function_name + " " + right.toModelica(), op_t.return_type, op_t.is_return_set);
			} else if (op_t.mtype == Signature.Type.FUNCTION) {
				return new Value (op_t.function_name +"(" + right.toModelica() + ", " + left.toModelica() + ")", op_t.return_type, op_t.is_return_set);
				
			} else if (op_t.mtype == Signature.Type.SET_OP) { // generate a set operator
				
				
				
				String block_name = op_t.function_name + "int" + counter;
				String block_type = op_t.function_name.replace(".", "_") + counter++;
				StringBuffer set_block = new StringBuffer("model " + block_type + "\n ") ;
				StringBuffer for_loops = new StringBuffer("") ;
				StringBuffer for_loop_exp = new StringBuffer("") ;
				
				Signature singular_op = OperatorMapping.is_defined(operators_map, op, left.type, right.type, false, false);
				if (singular_op== null) 
					throw new ParseCancellationException("Cannot apply operator to set elements : " + op + " on " + left.type + " and " + right.type +'\n');
				
				if (left.isSet && right.isSet) {
					
					
				}else if (left.isSet) {
					
					for (int i=0; i< left.setPath.size()-1; i++) {
						for_loops.append("for i" +i+ " in " + left.setPath + "loop");
						//for_loop_exp.append(left.setPath[i] + "[i"+i+"]");
					}
				}
				else {
					
				}
				
				set_block.append("end " + block_type + ";\n");
				
				localFunctionCalls.append(set_block);
				
				return new Value (block_name + ".out", op_t.return_type, op_t.is_return_set);
			}
			
			// operator translates to block instantiation
			String name=op_t.temp_var_name.replace('.', '_')+counter;
			System.out.println("VALUES: " + op_t.variable_names.get(0) + " " + op_t.function_name);
			
			String res = op_t.function_name+ " " + name+ "("+ op_t.variable_names.get(0) + " = "+left.toModelica()+","
					+ op_t.variable_names.get(1) + " = "+right.toModelica()+");\n";
			
			localFunctionCalls.append(res);
			counter++;
			
			return new Value (name + ".out", op_t.return_type, op_t.is_return_set);
				
		}

	@Override
	public Value visitConstant(crmlParser.ConstantContext ctx) {

		// TODO fix proper type conversion

		if (ctx.boolean_value() != null)
			return visit(ctx.boolean_value());

		if (ctx.string() != null)
			return new Value(ctx.string().getText(), "String");

		if (ctx.number() != null) {
			Value v = new Value(ctx.number().getText(), "Undefined", ctx.alias());
			if (ctx.number().getText().contains("."))
				v.type = "Real";
			else
				v.type = "Integer";
			if (ctx.alias() != null) {
				throwIfAliasBracketMissing(ctx.alias());
				if (!this.alias_to_user_type.containsKey(v.aliasInfo.alias)) {
					String errorMessage = "Type with alias '" + Utilities.blue(v.aliasInfo.alias) + "' has not been defined";
					Utilities.throwCompilerError(ctx.getStart(), errorMessage, v.aliasInfo.range);
				}
				v.type = this.alias_to_user_type.get(v.aliasInfo.alias);
			}
			return v;
		}

		if (ctx.time() != null)
			return new Value("time", "Real");

		String val = ctx.getText();

		throw new ParseCancellationException("Unable to evaluate constant " + val + '\n');
	}

	@Override
	public Value visitBoolean_value(crmlParser.Boolean_valueContext ctx) {
		String bool_val;

		bool_val = ctx.getText();

		switch (bool_val) {
			case "true":
				return new Value("CRMLtoModelica.Types.Boolean4.true4", "Boolean");
			case "false":
				return new Value("CRMLtoModelica.Types.Boolean4.false4", "Boolean");
			case "undecided":
				return new Value("CRMLtoModelica.Types.Boolean4.undecided", "Boolean");
			case "undefined":
				return new Value("CRMLtoModelica.Types.Boolean4.undefined", "Boolean");
			default:
				logger.error("Not a valid value for a boolean");
				throw new ParseCancellationException("Not a valid value for a boolean " + ctx.getText() + '\n');

		}

	}

	private void throwIfAliasBracketMissing(AliasContext ctx) {
		String alias = ctx.getText();
		String potential_missing = null;
		if (alias.contains("missing '['") || !alias.startsWith("["))
			potential_missing = "[";
		else if (alias.contains("missing ']'") || !alias.endsWith("]"))
			potential_missing = "]";

		if (potential_missing != null) {
			Range range = getRange(ctx.getStart(), ctx.getStop());
			String error_message = "'" + Utilities.blue(potential_missing) + "' missing for alias";
			Utilities.throwCompilerError(ctx.getStart(), error_message, range);
		}
	}

	private Boolean convertValue(Value value, String from, String to) {
		Double currentVal = Double.parseDouble(value.getValue());
		UserType fromType = this.user_types.get(from);
		UserType toType = this.user_types.get(to);

		if (fromType.SIUnit.equals(toType.SIUnit)) {
			currentVal = toType.SIToUser(fromType.userToSI(currentVal));
			value.setValue(currentVal.toString());
			return true;
		}

		return false;
	}

	private void convertFromSIUnit(Value value, String SIUnit, String to, Token lineToken,
								   Token fromStartToken, Token fromStopToken,
								   Token toStartToken, Token toStopToken
	) {
		Double currentVal = Double.parseDouble(value.getValue());
		UserType toType = this.user_types.get(to);

		if (!SIUnit.equals(toType.SIUnit)) {
			String errorMessage = "Incompatible conversion of SIUnit '" + Utilities.blue(SIUnit)
								+ "' and user unit '"
								+ Utilities.blue(to + " (" + this.user_types.get(to).SIUnit + ")") + "'";

			ArrayList<Range> ranges = new ArrayList<Range>();
			ranges.add(getRange(fromStartToken, fromStopToken));
			ranges.add(getRange(toStartToken, toStopToken));

			Utilities.throwCompilerError(lineToken, errorMessage, ranges);
		}

		currentVal = toType.SIToUser(currentVal);
		value.setValue(currentVal.toString());
	}

	private Value performOperationOnUserTypes(String op, String leftVar, String leftType, String rightVar, String rightType) {
		String SIUnit = this.user_types.get(leftType).SIUnit;
		if (!SIUnit.equals(this.user_types.get(rightType).SIUnit))
			throw new CRMLTranslationException.SIUnitMismatchException("SIUnit");

		Double leftVal;
		Boolean leftValDerivedFromVar = false;
		if (this.var_to_val.containsKey(leftVar)) {
			leftValDerivedFromVar = true;
			leftVal = this.user_types.get(leftType).userToSI(Double.parseDouble(this.var_to_val.get(leftVar)));
		}
		else if (isNumeric(leftVar))
			leftVal = this.user_types.get(leftType).userToSI(Double.parseDouble(leftVar));
		else
			throw new ParseCancellationException("Unable to convert " + leftVar + " to double");

		Double rightVal;
		Boolean rightValDerivedFromVar = false;
		if (this.var_to_val.containsKey(rightVar)) {
			rightValDerivedFromVar = true;
			rightVal = this.user_types.get(rightType).userToSI(Double.parseDouble(this.var_to_val.get(rightVar)));
		}
		else if (isNumeric(rightVar))
			rightVal = this.user_types.get(rightType).userToSI(Double.parseDouble(rightVar));
		else
			throw new ParseCancellationException("Unable to convert " + rightVar + " to double");

		String implicitConversionInfo = "";
		if ((leftValDerivedFromVar || rightValDerivedFromVar) && !leftType.equals(rightType)) {
			implicitConversionInfo = "implicitConversion:";
		}

		Double res = 0.0;
		switch (op) {
			case "+":
				res = leftVal + rightVal;
				break;
			case "-":
				res = leftVal - rightVal;
				break;
			default:
				throw new CRMLTranslationException.InvalidUserTypeOpException("SIUnit op");
		}
		return new Value(res.toString(), implicitConversionInfo + "SIUnit:" + SIUnit);
	}

	private Range getRange(Token startToken, Token stopToken) {
		return new Range(startToken.getCharPositionInLine(), stopToken.getCharPositionInLine() + stopToken.getText().length());
	}

	private Boolean isNumeric(String str) {
		try {
			Double.parseDouble(str);
			return true;
		} catch (NumberFormatException e) {
			return false;
		}
	}

	public void dump_userOperators() {
		for (Entry<String, Signature> e : user_operators.entrySet()) {
			System.out.println("operator " + e.getKey() + "\n");
		}
	}

}
