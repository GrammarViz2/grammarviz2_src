package net.seninp.grammarviz.cli;

import com.beust.jcommander.IParameterValidator;
import com.beust.jcommander.ParameterException;

/**
 * Rejects every value of a CLI's main parameter. JCommander puts each argument it does not
 * recognise there, an unknown option such as {@code --bogus} as well as a stray word, so without
 * this check the CLI ran with its defaults and exited 0. The CLIs take no positional arguments.
 */
public class UnknownArgumentValidator implements IParameterValidator {

  @Override
  public void validate(String name, String value) throws ParameterException {
    if (value.startsWith("-")) {
      throw new ParameterException("unknown option: " + value);
    }
    throw new ParameterException("unexpected argument: " + value);
  }

}
