package org.openmodelica.crml.compiler;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.slf4j.Logger;
import org.openmodelica.crml.compiler.omc.CompileSettings;
import org.openmodelica.crml.compiler.omc.ModelicaSimulationException;
import org.openmodelica.crml.compiler.omc.OMCUtil;
import org.openmodelica.crml.compiler.omc.OMCmsg;
import org.openmodelica.crml.compiler.translation.Value;
import org.openmodelica.crml.compiler.translation.crmlVisitorImpl;
import org.openmodelica.crml.language.util.Parser;
import org.openmodelica.crml.language.util.Parser.ParserResult;
import org.slf4j.LoggerFactory;

/**
 * Main entry point for the crmlc compiler
 * 
 * @author Lena Buffoni
 * @version 1.0
 */
public class CRMLC {

  private static final Logger logger = LoggerFactory.getLogger(CRMLC.class);

  public static void main(String[] args) throws Exception {
    CommandLineArgs cmd = CommandLineArgs.parse(true, args);
    if (cmd == null) {
      return;
    }

    CompileSettings cs = cmd.projectToOMCSettings();

    logger.trace("Output dir: {}", cmd.outputDir);
    // remove quotes if they exist
    // cmd.outputDir = cmd.outputDir.replace("\"", "");

    File out_dir = cmd.outputDir.toFile();
    out_dir.mkdir();

    logger.atTrace()
        .setMessage("Directory for generated .mo files: [{}] absolute path: [{}]")
        .addArgument(out_dir::getPath)
        .addArgument(out_dir::getAbsolutePath)
        .log();

    for (String f : cmd.files) {
      // remove quotes if they exist
      Path path = Paths.get(f.replace("\"", ""));
      File file = path.toFile();
      String[] testFiles;
      if (file.isDirectory()) {
        testFiles = file.list();
        for (String test : testFiles) {
          if (test.endsWith(".crml")) {
            logger.trace("Translating test: {}", test);
            parse_file(Paths.get(test), cmd.outputDir, cmd.stacktrace, cmd.printAST,
                cmd.generateExternal, cmd.within, cmd.causal, cmd.externalsJson);
            if (cmd.simulate != null) {
              OMCmsg msg;
              try {
                msg = OMCUtil.compile(test, path, cs);
                if (msg.msg.contains("false"))
                  logger.error("Unable to load Modelica model {}\n omc fails with the following message: \n{}",
                      test, msg);
              } catch (ModelicaSimulationException e) {
                logger.error("Unable to simulate: {}\n", file);
              }
            }
          }
        }
      } else if (file.isFile()) {
        logger.trace("Translating file: {}", file);
        String stripped_file_name = Utilities.stripNameEndingAndPath(path);
        Path outputDir = cmd.outputDir.resolve(stripped_file_name);
        parse_file(path, outputDir, cmd.stacktrace,
            cmd.printAST, cmd.generateExternal, cmd.within, cmd.causal, cmd.externalsJson);
        if (cmd.simulate != null) {
          OMCmsg msg;
          try {
            msg = OMCUtil.compile(file.getPath(), cmd.outputDir, cs);// TODO: Why does it get path for Stripped file
                                                                     // name?
            if (msg.msg.contains("false"))
              logger.error("Unable to load Modelica model {}\n omc fails with the following message: \n{}",
                  file, msg);
          } catch (ModelicaSimulationException e) {
            logger.error("Unable to simulate: {}\n", file);
          }
        }
      } else
        logger.error("Translation error : {} is not a correct path", path);
    }

  }

  public static void parse_file(
      Path fullName,
      Path gen_dir, Boolean testMode, Boolean printAST,
      Boolean generateExternal,
      String within,
      Boolean causal) throws Exception {
    parse_file(fullName, gen_dir, testMode, printAST, generateExternal, within, causal, false);
  }

  public static void parse_file(
      Path fullName,
      Path gen_dir, Boolean testMode, Boolean printAST,
      Boolean generateExternal,
      String within,
      Boolean causal,
      Boolean externalsJson) throws Exception {

    try {
      ParserResult model = new Parser().parse(fullName);

      if (model.ast() == null)
        logger.error("Unable to parse: {}", fullName);

      if (printAST) {
        logger.atTrace().log(() -> "\nThe AST for the program: \n" + model.toPrettyTree());
      }

      if (externalsJson && model.ast() != null) {
        File json_file = gen_dir.resolve(Utilities.stripNameEndingAndPath(fullName) + "_externals.json").toFile();
        json_file.getParentFile().mkdirs();
        ExternalsExport export = new ExternalsExport((crml.language.grammar.crmlParser.DefinitionContext) model.ast());
        writeToFile(json_file, "", export.toJson(fullName.getFileName().toString()));
        logger.trace("Externals saved in: " + json_file);
      }

      List<String> external_var = new ArrayList<String>();
      crmlVisitorImpl visitor;

      if (generateExternal)
        visitor = new crmlVisitorImpl(model.parser(), external_var, causal);
      else
        visitor = new crmlVisitorImpl(model.parser(), causal);

      try {
        Value result = visitor.visit(model.ast());

        if (result != null) {
          File out_file = gen_dir.resolve(Utilities.stripNameEndingAndPath(fullName) + ".mo").toFile();
          out_file.getParentFile().mkdirs();

          System.out.println("File : " + out_file.toString() + " within : " + within);
          writeToFile(out_file, "\n", "within " + within + ";", result.toModelica());
          logger.trace("Translated: {}", fullName);
          logger.atTrace().setMessage("Output Modelica file: {}").addArgument(out_file::getAbsolutePath).log();

          if (generateExternal && !external_var.isEmpty()) {
            File ext_file = new File(gen_dir + java.io.File.separator +
                Utilities.stripNameEndingAndPath(fullName) + "_external.txt");
            writeToFile(ext_file, "\n", external_var.toArray());
            logger.trace("External variables saved in: {}", ext_file);
          }
        } else {
          logger.error("Unable to translate: {}\n", fullName);
          if (printAST) {
            logger.atTrace().log(() -> "\nThe AST for the program: \n" + model.toPrettyTree());
          }
          if (testMode)
            throw new Exception("Translation error");

        }

      } catch (ParseCancellationException e) {
        logger.error("Translation error: {}", e.toString(), e);
        if (printAST) {
          logger.atTrace().log(() -> "\nThe AST for the program: \n" + model.toPrettyTree());
        }
        if (testMode)
          throw e;
      } catch (Exception e) {
        logger.error("Uncaught error: {}", e.toString(), e);
        if (printAST) {
          logger.atTrace().log(() -> "\nThe AST for the program: \n" + model.toPrettyTree());
        }
        if (testMode)
          throw e;
      }
    } catch (Exception e) {
      logger.error("Uncaught error: {}", e.toString(), e);
      if (testMode)
        throw e;
    }
  }

  private static void writeToFile(File output, String separator, Object... blocks) throws IOException {
    BufferedWriter writer = new BufferedWriter(new FileWriter(output));
    for (Object block : blocks) {
      if (block != null) {
        writer.write(block.toString() + separator);
      }
    }
    writer.close();
  }
}
