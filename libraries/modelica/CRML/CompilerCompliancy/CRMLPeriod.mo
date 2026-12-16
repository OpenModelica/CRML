within CRML.CompilerCompliancy;

record CRMLPeriod
      Boolean isLeftBoundaryIncluded "If true, the left boundaries of the time periods are included";
      Boolean isRightBoundaryIncluded "If true, the right boundaries of the time periods are included";
    public
      CRMLEvent start_event;
      CRMLEvent close_event;
      Boolean is_open;
    annotation(
    Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "),
    version = "1.0");
end CRMLPeriod;