package com.jadecross.jademeter;

import org.apache.jmeter.gui.util.VerticalPanel;
import org.apache.jmeter.testelement.TestElement;
import org.apache.jmeter.timers.gui.AbstractTimerGui;

import javax.swing.*;
import java.awt.*;

/**
 * JMeter GUI Class (JadeMeter - Timer - Login Sync Hold)
 * Defines the GUI for the 'Barrier' synchronization timer.
 */
public class JadeMeterTimerLoginSyncHoldGui extends AbstractTimerGui {

    private JTextField activationStepField;
    private JTextField holdField;
    private JTextField scatterField;

    // UI components for the collapsible usage guide
    private JButton toggleUsageButton;
    private JPanel helpPanel;

    public JadeMeterTimerLoginSyncHoldGui() {
        init();
    }

    @Override
    public String getStaticLabel() {
        return "JadeMeter - Timer - Login Sync Hold";
    }

    @Override
    public String getLabelResource() {
        return getClass().getName();
    }

    /**
     * Configures the TestElement from the GUI values.
     * @param element TestElement
     */
    @Override
    public void modifyTestElement(TestElement element) {
        super.configureTestElement(element);
        if (element instanceof JadeMeterTimerLoginSyncHold) {
            JadeMeterTimerLoginSyncHold timer = (JadeMeterTimerLoginSyncHold) element;
            timer.setActivationStep(activationStepField.getText());
            timer.setHoldTime(holdField.getText());
            timer.setScatterTime(scatterField.getText());
        }
    }

    /**
     * Configures the GUI from the TestElement values.
     * @param element TestElement
     */
    @Override
    public void configure(TestElement element) {
        super.configure(element);
        if (element instanceof JadeMeterTimerLoginSyncHold) {
            JadeMeterTimerLoginSyncHold timer = (JadeMeterTimerLoginSyncHold) element;
            activationStepField.setText(timer.getActivationStep());
            holdField.setText(timer.getHoldTime());
            scatterField.setText(timer.getScatterTime());
        }
    }

    /**
     * Creates a new Timer TestElement.
     * @return TestElement
     */
    @Override
    public TestElement createTestElement() {
        JadeMeterTimerLoginSyncHold timer = new JadeMeterTimerLoginSyncHold();
        modifyTestElement(timer);
        return timer;
    }

    /**
     * Clears the GUI fields to their default values.
     */
    @Override
    public void clearGui() {
        super.clearGui();
        activationStepField.setText("1"); // Default step 1
        holdField.setText("0");
        scatterField.setText("0");
    }

    /**
     * Initializes the GUI component layout.
     */
    private void init() {
        setLayout(new BorderLayout(0, 5));
        setBorder(makeBorder());
        add(makeTitlePanel(), BorderLayout.NORTH);

        VerticalPanel mainContainer = new VerticalPanel();
        add(mainContainer, BorderLayout.CENTER);

        // --- 1. Control Panel ---

        // Sync Step Number
        JPanel stepPanel = new JPanel(new BorderLayout(5, 0));
        JLabel stepLabel = new JLabel("Sync Step Number:");
        activationStepField = new JTextField(10);
        stepPanel.add(stepLabel, BorderLayout.WEST);
        stepPanel.add(activationStepField, BorderLayout.CENTER);
        mainContainer.add(stepPanel);

        // Hold Time (sec)
        JPanel holdPanel = new JPanel(new BorderLayout(5, 0));
        JLabel holdLabel = new JLabel("Hold Time (sec):");
        holdField = new JTextField(10);
        holdPanel.add(holdLabel, BorderLayout.WEST);
        holdPanel.add(holdField, BorderLayout.CENTER);
        mainContainer.add(holdPanel);

        // Scatter Time (sec)
        JPanel scatterPanel = new JPanel(new BorderLayout(5, 0));
        JLabel scatterLabel = new JLabel("Scatter Time (sec):");
        scatterField = new JTextField(10);
        scatterPanel.add(scatterLabel, BorderLayout.WEST);
        scatterPanel.add(scatterField, BorderLayout.CENTER);
        mainContainer.add(scatterPanel);

        // Toggle Button for Usage Guide
        toggleUsageButton = new JButton("Show Usage Guide (+)");
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
        buttonPanel.add(toggleUsageButton);
        mainContainer.add(buttonPanel);

        // --- 2. Usage Guide Panel ---

        String helpText =
                "This timer is a JadeMeter Plugin by JADECROSS, developed by MGJIN, used for \"Spike Tests\" or \"One-time Workload Tests\".\n\n" +
                        "How it works: [1. Group Threads -> 2. Wait Together -> 3. Scatter Start]\n\n" +
                        "1. Thread Group Settings\n" +
                        "   - Loop Count: Must be set to '1'.\n" +
                        "   - Ramp-up period: Enter the thread creation time. (The timer references this time.)\n\n" +
                        "2. Timer Settings\n" +
                        "   - Location: (Most important!) Place this timer as a 'child' of the sampler that needs to initiate the sync.\n\n" +
                        "   Example 1: Multi-Step Sync (Two timers, two sync points)\n" +
                        "     Thread Group\n" +
                        "     - Login Sampler\n" +
                        "     - Bussiness Logic Sampler 1\n" +
                        "        - Timer (Sync Step Number: 1)\n" +
                        "     - Bussiness Logic Sampler 2\n" +
                        "     - Bussiness Logic Sampler 3\n" +
                        "        - Timer (Sync Step Number: 2)\n" +
                        "     - Bussiness Logic Sampler 4\n" +
                        "     (Execution Flow: [LampUp : Login] -> [SYNC 1] -> S1->S2->[SYNC 2]->S3->S4)\n\n" +
                        "   Example 2: Single Sync (One timer, Login Hold)\n" +
                        "     Thread Group\n" +
                        "     - Login Sampler\n" +
                        "     - Bussiness Logic Sampler 1\n" +
                        "        - Timer (Sync Step Number: 1)\n" +
                        "     - Bussiness Logic Sampler 2\n" +
                        "     - Bussiness Logic Sampler 3\n" +
                        "     - Bussiness Logic Sampler 4\n" +
                        "     (Execution Flow: [LampUp : Login] -> [SYNC 1]-> S1->S2->S3->S4)\n\n" +
                        "   - Sync Step Number\n" +
                        "     - The step number (order) when this timer should run. (for example, 1 or 2)\n\n" +
                        "   - Hold Time (sec)\n" +
                        "     - The time all threads will wait together *after* they have all gathered. (This is the main wait time.)\n\n" +
                        "   - Scatter Time (sec)\n" +
                        "     - How to release the threads after the Hold Time is over.\n" +
                        "     - '0' = All threads start at the same time (Spike Load)\n" +
                        "     - '60' = Threads start randomly over 60 seconds (Ramp-up Load)";

        JTextArea usageGuide = new JTextArea(helpText);
        usageGuide.setEditable(false);
        usageGuide.setOpaque(false);
        usageGuide.setFont(UIManager.getFont("Label.font"));
        usageGuide.setLineWrap(true);
        usageGuide.setWrapStyleWord(true);

        // Set fixed row height for internal scrollbar
        usageGuide.setRows(30);
        usageGuide.setColumns(10);

        helpPanel = new JPanel(new BorderLayout());
        helpPanel.setBorder(BorderFactory.createTitledBorder("Usage Guide"));

        JScrollPane scrollPane = new JScrollPane(usageGuide);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.setOpaque(false);
        scrollPane.getViewport().setOpaque(false);

        helpPanel.add(scrollPane, BorderLayout.CENTER);

        // Default state: collapsed (invisible)
        helpPanel.setVisible(false);

        mainContainer.add(helpPanel);

        // Add ActionListener for toggling
        toggleUsageButton.addActionListener(e -> {
            boolean isVisible = helpPanel.isVisible();
            helpPanel.setVisible(!isVisible);
            toggleUsageButton.setText(isVisible ? "Show Usage Guide (+)" : "Hide Usage Guide (-)");

            mainContainer.revalidate();
            mainContainer.repaint();
        });
    }
}