# Architecture

## 1. Project Description

This project aims to turn any kitchen into a smart kitchen by monitoring and managing kitchen appliances through a local network.

The system supports two types of appliances:

1. Appliances with built-in network connectivity.
2. Appliances equipped with manually installed sensors and single-board computers.

All appliances communicate with a central server, which collects their data and provides configuration options when available.

The project is divided into three main components:

1. User interface: Displays appliance information and provides configuration options.
2. Appliance controllers: Collect data from appliances and execute configuration commands.
3. Central server: Handles communication with appliance controllers and provides data to the user interface.

## 2. Architectural Patterns

The system follows two architectural patterns:

- Model-View-Controller (MVC).
- Client-Server (C-S).

These patterns describe different aspects of the system and are intended to work together.

## 3. Model-View-Controller (MVC)

MVC separates the application into three main components.

### 3.1. Model

Responsible for managing application data and the logic associated with it.

In this project, it represents information collected from appliances, such as temperatures, operating states and configuration options.

It also manages access to the data and maintains the information required by the application.

### 3.2. View

Responsible for presenting information to the end user.

In this project, it corresponds to the user interface, where users can consult appliance data and access available configuration options.

Its responsibility is to display information clearly without directly managing application data.

### 3.3. Controller

Responsible for handling interactions between the user, the model and the view.

It processes user actions and requests the necessary operations from the model.

In this project, it handles actions such as requesting appliance status or modifying configuration parameters.

## 4. Client-Server (C-S)

This architecture divides the system into clients and a central server that communicate through the local network.

### 4.1. Client

Responsible for requesting information or services from the server.

In this project, there are two main types of clients:

- User interface: Requests appliance information and sends configuration changes.
- Appliance controllers: Send collected data to the central server and receive configuration commands.

### 4.2. Server

Responsible for receiving and processing client requests while centralizing system data and communication.

In this project, the server:

- Receives data collected by appliance controllers.
- Makes appliance information available to the user interface.
- Processes configuration requests.
- Sends the corresponding commands to appliance controllers.
- Coordinates communication with the different appliances.

### 4.3. Communication

Communication between the different components takes place through the local network.

The user interface and appliance controllers communicate with the central server without requiring direct communication between one another.

This organization centralizes system management and facilitates the integration of new appliances without requiring changes to the existing components.

## 5. Architectural Considerations

- The central server is the main communication point of the system.
- Appliance controllers should operate independently of the user interface.
- The user interface should not communicate directly with appliance controllers.
- Communication protocols and a formats must be defined before implementing the corresponding integrations.
- New appliances should be integrable without requiring significant modifications to the existing system.

The architecture is subject to change as the project develops and implementation requirements become clearer.

