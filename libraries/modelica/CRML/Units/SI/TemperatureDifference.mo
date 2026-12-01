within CRML.Units.SI;

type TemperatureDifference = Real(final quantity = "ThermodynamicTemperature", final unit = "K") annotation(
        absoluteValue = false,
    Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "),
    version = "1.0");