within CRML.ETL.Types;

record WhileLocator "Description of a while locator"
        Boolean timePeriod "Represents the different time periods of the time locator";
        Boolean4 clock "Clock ticks";
        Boolean isLeftBoundaryIncluded "true if left boundary belongs to the CTL";
        Boolean isRightBoundaryIncluded "true if right boundary belongs to the CTL";
        annotation(
          Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    <html>

</html>"),
    version = "1.0");
      end WhileLocator;