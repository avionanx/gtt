package org.gtt;


import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

public class Main {
  static {
    System.setProperty("log4j.skipJansi", "false");
    System.setProperty("log4j2.configurationFile", "log4j2.xml");
  }
  private static final Logger LOGGER = LogManager.getFormatterLogger(Main.class);

  public static void main(final String[] args) throws IOException {
    final Path workingDirectory = Path.of(".").toAbsolutePath().normalize();
    LOGGER.info("Working directory: %s", workingDirectory);
    LOGGER.info("Params: %s", Arrays.toString(args));

    if(args.length == 0) {
      LOGGER.info("Usage: input.glb output");
      System.exit(1);
      return;
    }

    final Path inputFile = workingDirectory.resolve(args[0]);
    final Path outputFile = workingDirectory.resolve(args[1]);

    final Scene scene = new Scene(inputFile);
    final TMD tmd = new TMD(scene);
    final FileData data = new ExpandableFileData(1);
    tmd.writeData(data);

    Files.createDirectories(outputFile.getParent());
    Files.write(outputFile, data.getBytes(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
    LOGGER.info("File written: %s", outputFile);
  }
}
