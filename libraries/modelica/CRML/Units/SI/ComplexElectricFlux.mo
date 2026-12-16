within CRML.Units.SI;

operator record ComplexElectricFlux = Complex(redeclare CRML.Units.SI.ElectricFlux re, redeclare CRML.Units.SI.ElectricFlux im) "Complex electric flux" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");