within CRML.Units.SI;

operator record ComplexElectricFieldStrength = Complex(redeclare CRML.Units.SI.ElectricFieldStrength re, redeclare CRML.Units.SI.ElectricFieldStrength im) "Complex electric field strength" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");